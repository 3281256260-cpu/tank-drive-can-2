// SPDX-License-Identifier: MIT
package com.nextinnovation.team8214.subsystem.ball;

import static org.junit.jupiter.api.Assertions.*;

import com.nextinnovation.team8214.subsystem.ball.BallIOSrxCan.Reading;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.wpilib.command2.CommandScheduler;

class BallIOSrxCanTest {
  private static final Reading HEALTHY = new Reading(12.0, false, false, "", "none");

  private static final class FakeMotor implements BallIOSrxCan.Motor {
    Reading reading = HEALTHY;
    String configError = "";
    String outputError = "";
    String neutralError = "";
    boolean inverted;
    boolean closed;
    int outputCalls;
    double percent;

    @Override public String configure(boolean inverted) {
      this.inverted = inverted;
      return configError;
    }

    @Override public Reading read() { return reading; }

    @Override public String setPercentOutput(double value) {
      outputCalls++;
      if (outputError.isEmpty()) percent = value;
      return outputError;
    }

    @Override public String neutralOutput() {
      if (neutralError.isEmpty()) percent = 0.0;
      return neutralError;
    }

    @Override public void close() { closed = true; }
  }

  private static final class Fixture implements AutoCloseable {
    final FakeMotor intake = new FakeMotor();
    final FakeMotor shooter = new FakeMotor();
    final BallIO.Inputs inputs = new BallIO.Inputs();
    final List<Integer> leases = new ArrayList<>();
    final BallIOSrxCan io;
    boolean teleop = true;
    long frames = 1;

    Fixture() { this(""); }

    Fixture(String intakeConfigError) {
      intake.configError = intakeConfigError;
      io = new BallIOSrxCan(new BallIOSrxCan.Motor[] {intake, shooter},
          () -> teleop, () -> frames, leases::add);
    }

    void refresh() { io.updateInputs(inputs); }

    void assertStopped() {
      assertEquals(0.0, intake.percent);
      assertEquals(0.0, shooter.percent);
    }

    @Override public void close() { io.close(); }
  }

  @Test
  void startsLockedAndClampsTheTwoOutputsAfterHealthyCanReads() {
    try (var f = new Fixture()) {
      assertEquals(BallConfig.SRX_INTAKE_INVERTED, f.intake.inverted);
      assertEquals(BallConfig.SRX_SHOOTER_INVERTED, f.shooter.inverted);
      f.io.setOutput(1, -1);
      f.assertStopped();
      f.frames = 0;
      f.refresh();
      assertFalse(f.inputs.hardwareReady);
      assertTrue(f.inputs.status.contains("RX normalizer awaiting first frame"));
      f.io.setOutput(1, -1);
      assertTrue(f.leases.isEmpty());
      f.frames = 1;
      f.refresh();
      assertTrue(f.inputs.hardwareReady);
      assertTrue(f.inputs.status.contains("intake ID4 / shooter ID5"));
      f.io.setOutput(1, -1);
      assertEquals(BallConfig.MAX_OUTPUT, f.intake.percent);
      assertEquals(-BallConfig.MAX_OUTPUT, f.shooter.percent);
      f.refresh();
      assertEquals(f.intake.percent, f.inputs.commandedIntake);
      assertEquals(f.shooter.percent, f.inputs.commandedShooter);
      f.io.setOutput(0, 0);
      f.assertStopped();
      assertEquals(List.of(100), f.leases);
    }
  }

  @Test
  void disabledAndInvalidCommandsDoNotRenewTheLease() {
    try (var f = new Fixture()) {
      f.refresh();
      f.io.setOutput(0.1, 0.2);
      f.teleop = false;
      f.io.setOutput(0.1, 0.2);
      f.assertStopped();
      f.refresh();
      assertTrue(f.inputs.hardwareReady, "Disabled keeps diagnostics available");
      f.teleop = true;
      f.io.setOutput(0.1, 0.2);
      f.io.setOutput(Double.NaN, 0.2);
      f.assertStopped();
      f.io.setOutput(0.1, Double.POSITIVE_INFINITY);
      assertEquals(List.of(100, 100), f.leases);
    }
  }

  @Test
  void staleReadsLowVoltageAndActiveFaultsStopBothMotors() {
    var badReadings = List.of(
        new Reading(12.0, false, false, "busVoltage=CAN_MSG_STALE; ", "none"),
        new Reading(6.0, false, false, "", "none"),
        new Reading(Double.NaN, false, false, "", "none"),
        new Reading(12.0, true, false, "", "HardwareFailure"),
        new Reading(12.0, false, true, "", "UnderVoltage"));
    for (var reading : badReadings) {
      try (var f = new Fixture()) {
        f.refresh();
        f.io.setOutput(0.1, -0.2);
        f.shooter.reading = reading;
        f.refresh();
        assertFalse(f.inputs.hardwareReady);
        assertTrue(f.inputs.status.contains("shooter ID5 status:"));
        f.io.setOutput(0.1, -0.2);
        f.assertStopped();
        assertEquals(List.of(100), f.leases);
        f.shooter.reading = HEALTHY;
        f.refresh();
        assertTrue(f.inputs.hardwareReady, "A read-only fault can recover when status is healthy");
        f.assertStopped();
      }
    }
  }

  @Test
  void failedCurrentLimitOrRampConfigurationPreventsAllOutput() {
    for (String setting : List.of("enableCurrentLimit", "openLoopRamp")) {
      try (var f = new Fixture(setting + "=CAN_MSG_STALE; ")) {
        f.refresh();
        assertFalse(f.inputs.hardwareReady);
        assertTrue(f.inputs.status.contains("intake ID4 config: " + setting + "="));
        f.io.setOutput(0.1, -0.2);
        f.assertStopped();
        assertTrue(f.leases.isEmpty());
      }
    }
  }

  @Test
  void aSecondMotorWriteErrorStopsBothAndLatchesUntilRestart() {
    try (var f = new Fixture()) {
      f.refresh();
      f.shooter.outputError = "PercentOutput=TxFailed; ";
      f.io.setOutput(0.1, -0.2);
      assertEquals(1, f.intake.outputCalls);
      f.assertStopped();
      f.shooter.outputError = "";
      f.refresh();
      assertFalse(f.inputs.hardwareReady);
      assertTrue(f.inputs.status.contains("shooter ID5 output: PercentOutput=TxFailed; latched"));
      f.io.setOutput(0.1, -0.2);
      f.assertStopped();
      assertEquals(List.of(100), f.leases);
    }
  }

  @Test
  void neutralErrorStillStopsTheOtherMotorAndCloseDisarmsTheIo() {
    try (var f = new Fixture()) {
      f.refresh();
      f.io.setOutput(0.1, -0.2);
      f.intake.neutralError = "neutralOutput=TxFailed; ";
      f.io.stop();
      assertEquals(0.0, f.shooter.percent);
      f.refresh();
      assertFalse(f.inputs.hardwareReady);
      assertTrue(f.inputs.status.contains("intake ID4 output: neutralOutput=TxFailed; latched"));
      f.intake.neutralError = "";
      f.io.close();
      f.io.setOutput(0.1, -0.2);
      f.refresh();
      assertFalse(f.inputs.hardwareReady);
      assertTrue(f.intake.closed && f.shooter.closed);
      f.assertStopped();
      assertEquals(List.of(100), f.leases);
    }
  }

  @Test
  void staleBallCommandNeutralizesTheSrxPairEvenWithHealthyCan() {
    try (var f = new Fixture()) {
      double[] time = {0.0};
      var ball = new Ball(f.io, () -> f.teleop, () -> time[0]);
      try {
        ball.periodic();
        ball.setControls(false, false, false, false, true);
        ball.setControls(true, false, false, false, true);
        ball.setControls(false, false, false, false, true);
        assertEquals(BallConfig.MAX_OUTPUT, f.intake.percent);
        assertEquals(-BallConfig.MAX_OUTPUT, f.shooter.percent);
        time[0] = BallConfig.COMMAND_TIMEOUT_SECONDS + 0.01;
        ball.periodic();
        f.assertStopped();
        assertEquals(List.of(100, 100), f.leases);
      } finally {
        ball.close();
        CommandScheduler.getInstance().unregisterSubsystem(ball);
      }
    }
  }

  @Test
  void watchdogDiscardsTimedShotInsteadOfFeedingAfterAStall() {
    try (var f = new Fixture()) {
      double[] time = {0.0};
      var ball = new Ball(f.io, () -> f.teleop, () -> time[0]);
      try {
        ball.periodic();
        ball.setControls(false, false, false, false, true);
        ball.setControls(false, false, false, true, true);
        assertEquals(BallConfig.MAX_OUTPUT, f.intake.percent);
        assertEquals(0, f.shooter.percent);
        time[0] = Math.max(BallConfig.COMMAND_TIMEOUT_SECONDS, BallConfig.AUTO_SHOT_SPINUP_SECONDS)
            + 0.01;
        ball.periodic();
        f.assertStopped();
        ball.setControls(false, false, false, true, true);
        f.assertStopped();
        ball.setControls(false, false, false, false, true);
        f.assertStopped();
        assertEquals(List.of(100), f.leases);
      } finally {
        ball.close();
        CommandScheduler.getInstance().unregisterSubsystem(ball);
      }
    }
  }
}
