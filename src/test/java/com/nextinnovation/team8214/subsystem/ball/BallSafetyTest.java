// SPDX-License-Identifier: MIT
package com.nextinnovation.team8214.subsystem.ball;

import static org.junit.jupiter.api.Assertions.*;
import com.nextinnovation.team8214.Config;
import org.junit.jupiter.api.Test;
import org.wpilib.command2.CommandScheduler;

class BallSafetyTest {
  private static final class FakeIO implements BallIO {
    boolean ready = true;
    boolean closed;
    int neutralCalls;
    double intake;
    double shooter;
    public void updateInputs(Inputs inputs) {
      inputs.hardwareReady = ready && !closed;
      inputs.status = ready ? "test ready" : "test blocked";
      inputs.commandedIntake = intake;
      inputs.commandedShooter = shooter;
    }
    public void setOutput(double intake, double shooter) { this.intake = intake; this.shooter = shooter; }
    public void stop() { neutralCalls++; intake = 0; shooter = 0; }
    public void close() { stop(); closed = true; }
  }

  private void stopped(FakeIO io) { assertEquals(0, io.intake); assertEquals(0, io.shooter); }
  private void cleanup(Ball ball) {
    ball.close();
    CommandScheduler.getInstance().unregisterSubsystem(ball);
  }

  @Test
  void constructionAndUninitializedHardwareCannotDrive() {
    var io = new FakeIO();
    var ball = new Ball(io, () -> true, () -> 0);
    try {
      stopped(io);
      ball.setControls(true, false, false, false, true);
      stopped(io);
    } finally { cleanup(ball); }
  }

  @Test
  void tapLbKeepsIntakingAcrossManyWatchdogPeriodsWhileCommandsAreRefreshed() {
    var io = new FakeIO();
    double[] time = {0};
    var ball = new Ball(io, () -> true, () -> time[0]);
    double p = BallConfig.MAX_OUTPUT;
    try {
      ball.periodic();
      ball.setControls(false, false, false, false, true);
      ball.setControls(true, false, false, false, true);
      for (int cycle = 1; cycle <= 500; cycle++) {
        time[0] = cycle * Config.LOOP_PERIOD_SEC;
        ball.periodic();
        ball.setControls(false, false, false, false, true);
        assertEquals(p, io.intake);
        assertEquals(-p, io.shooter);
      }
    } finally { cleanup(ball); }
  }

  @Test
  void rbReplacesIntakeOutputsWithoutNeutralizingAndReleaseStopsBothMotors() {
    var io = new FakeIO();
    var ball = new Ball(io, () -> true, () -> 0);
    double p = BallConfig.MAX_OUTPUT;
    try {
      ball.periodic();
      ball.setControls(false, false, false, false, true);
      ball.setControls(true, false, false, false, true);
      ball.setControls(false, false, false, false, true);
      assertEquals(p, io.intake);
      assertEquals(-p, io.shooter);
      int neutralBeforeShoot = io.neutralCalls;
      ball.setControls(false, true, false, false, true);
      assertEquals(p, io.intake);
      assertEquals(p, io.shooter);
      assertEquals(neutralBeforeShoot, io.neutralCalls, "No neutral command during the switch");
      ball.setControls(false, false, false, false, true);
      stopped(io);
    } finally { cleanup(ball); }
  }

  @Test
  void ltThresholdEjectsBothMotorsAndReleaseClearsLatchedIntake() {
    var io = new FakeIO();
    var ball = new Ball(io, () -> true, () -> 0);
    double threshold = BallConfig.EJECT_TRIGGER_THRESHOLD;
    double cap = BallConfig.MAX_OUTPUT;
    try {
      ball.periodic();
      ball.setControls(false, false, false, false, true);
      ball.setControls(true, false, false, false, true);
      ball.setControls(false, false, false, false, Math.nextDown(threshold), true);
      assertEquals(cap, io.intake);
      assertEquals(-cap, io.shooter);

      ball.setControls(false, false, false, false, threshold, true);
      assertEquals(Math.clamp(BallConfig.EJECT_INTAKE_SHOOTER_OUTPUT, -cap, cap), io.intake);
      assertEquals(Math.clamp(BallConfig.EJECT_INDEXER_OUTPUT, -cap, cap), io.shooter);
      ball.setControls(false, false, false, false, 0.0, true);
      stopped(io);
    } finally { cleanup(ball); }
  }

  @Test
  void bStopsEjectionUntilLtIsReleasedAndPressedAgain() {
    var io = new FakeIO();
    var ball = new Ball(io, () -> true, () -> 0);
    try {
      ball.periodic();
      ball.setControls(false, false, false, false, true);
      ball.setControls(false, false, false, false, 1.0, true);
      double ejectOutput = io.intake;
      assertTrue(ejectOutput < 0);
      ball.setControls(false, false, true, false, 1.0, true);
      stopped(io);
      ball.setControls(false, false, false, false, 1.0, true);
      stopped(io);
      ball.setControls(false, false, false, false, 0.0, true);
      stopped(io);
      ball.setControls(false, false, false, false, 1.0, true);
      assertEquals(ejectOutput, io.intake);
    } finally { cleanup(ball); }
  }

  @Test
  void tappingBStopsBothMotorsAndHeldBumpersCannotRestartThem() {
    var io = new FakeIO();
    var ball = new Ball(io, () -> true, () -> 0);
    double p = BallConfig.MAX_OUTPUT;
    try {
      ball.periodic();
      ball.setControls(false, false, false, false, true);
      ball.setControls(true, false, false, false, true);
      ball.setControls(false, false, false, false, true);
      assertEquals(-p, io.shooter);
      ball.setControls(false, false, true, false, true);
      stopped(io);
      ball.setControls(false, false, false, false, true);
      stopped(io);

      ball.setControls(false, true, false, false, true);
      assertEquals(p, io.shooter);
      ball.setControls(true, true, true, false, true);
      stopped(io);
      ball.setControls(true, true, false, false, true);
      stopped(io);
      ball.setControls(false, false, false, false, true);
      stopped(io);
      ball.setControls(true, false, false, false, true);
      assertEquals(p, io.intake);
      assertEquals(-p, io.shooter);
    } finally { cleanup(ball); }
  }

  @Test
  void bCancelsEitherTimedShotPhaseAndHeldXDoesNotRestart() {
    for (boolean duringFeed : new boolean[] {false, true}) {
      var io = new FakeIO();
      double[] time = {0};
      var ball = new Ball(io, () -> true, () -> time[0]);
      double p = BallConfig.MAX_OUTPUT;
      try {
        ball.periodic();
        ball.setControls(false, false, false, false, true);
        ball.setControls(false, false, false, true, true);
        assertEquals(p, io.intake);
        assertEquals(0, io.shooter);
        if (duringFeed) {
          while (time[0] < BallConfig.AUTO_SHOT_SPINUP_SECONDS) {
            time[0] += Config.LOOP_PERIOD_SEC;
            ball.periodic();
            ball.setControls(false, false, false, true, true);
          }
          assertEquals(p, io.intake);
          assertEquals(p, io.shooter);
        }
        ball.setControls(false, false, true, true, true);
        stopped(io);
        ball.setControls(false, false, false, true, true);
        stopped(io);
        ball.setControls(false, false, false, false, true);
        stopped(io);
        ball.setControls(false, false, false, true, true);
        assertEquals(p, io.intake);
        assertEquals(0, io.shooter);
      } finally { cleanup(ball); }
    }
  }

  @Test
  void disconnectClearsIntakeAndReconnectingWithAButtonHeldDoesNotRestart() {
    var io = new FakeIO();
    var ball = new Ball(io, () -> true, () -> 0);
    try {
      ball.periodic();
      ball.setControls(false, false, false, false, true);
      ball.setControls(true, false, false, false, true);
      ball.setControls(false, false, false, false, true);
      assertEquals(-BallConfig.MAX_OUTPUT, io.shooter);
      ball.setControls(false, false, false, false, false);
      stopped(io);
      ball.setControls(false, true, false, false, true);
      stopped(io);
      ball.setControls(false, false, false, false, true);
      stopped(io);
    } finally { cleanup(ball); }
  }

  @Test
  void disableHardwareFailureAndTimeoutStopAndClearLatchedIntake() {
    var io = new FakeIO();
    boolean[] enabled = {true};
    double[] time = {0};
    var ball = new Ball(io, () -> enabled[0], () -> time[0]);
    try {
      double p = BallConfig.MAX_OUTPUT;
      ball.periodic();
      ball.setControls(false, false, false, false, true);
      ball.setControls(true, false, false, false, true);
      assertEquals(-p, io.shooter);
      enabled[0] = false;
      ball.periodic();
      stopped(io);
      ball.setControls(false, true, false, false, true);
      stopped(io);
      enabled[0] = true;
      ball.periodic();
      ball.setControls(false, true, false, false, true);
      stopped(io);
      ball.setControls(false, false, false, false, true);
      ball.setControls(true, false, false, false, true);
      assertEquals(-p, io.shooter);

      io.ready = false;
      ball.periodic();
      stopped(io);
      io.ready = true;
      ball.periodic();
      ball.setControls(true, false, false, false, true);
      stopped(io);
      ball.setControls(false, false, false, false, true);
      ball.setControls(true, false, false, false, true);
      ball.setControls(false, false, false, false, true);
      assertEquals(-p, io.shooter);

      time[0] = BallConfig.COMMAND_TIMEOUT_SECONDS + 0.01;
      ball.periodic();
      stopped(io);
      ball.setControls(false, false, false, false, true);
      stopped(io);
    } finally { cleanup(ball); }
    assertTrue(io.closed);
    stopped(io);
  }

  @Test
  void commandInterruptionStopsUpperMechanism() {
    var io = new FakeIO();
    var ball = new Ball(io, () -> true, () -> 0);
    try {
      ball.periodic();
      ball.setControls(false, false, false, false, true);
      var command = ball.runEnd(() -> ball.setControls(true, false, false, false, true), ball::stop);
      command.execute();
      assertEquals(BallConfig.MAX_OUTPUT, io.intake);
      assertEquals(-BallConfig.MAX_OUTPUT, io.shooter);
      command.end(true);
      stopped(io);
      ball.setControls(false, false, false, false, true);
      stopped(io);
    } finally { cleanup(ball); }
  }

  @Test
  void simulationCapsRejectsInvalidAndClosesSafely() {
    var io = new BallIOSim();
    var inputs = new BallIO.Inputs();
    io.setOutput(1, -1); io.updateInputs(inputs);
    assertTrue(inputs.hardwareReady);
    assertEquals(BallConfig.MAX_OUTPUT, inputs.commandedIntake);
    assertEquals(-BallConfig.MAX_OUTPUT, inputs.commandedShooter);
    io.setOutput(Double.NaN, 1); io.updateInputs(inputs);
    assertEquals(0, inputs.commandedIntake);
    assertEquals(0, inputs.commandedShooter);
    io.close(); io.setOutput(1, 1); io.updateInputs(inputs);
    assertFalse(inputs.hardwareReady);
    assertEquals(0, inputs.commandedIntake);
    assertEquals(0, inputs.commandedShooter);
  }

  @Test
  void failedHardwareFallbackNeverAllowsMotion() {
    var io = new BallIOSim(false, "load failure");
    var inputs = new BallIO.Inputs();
    io.setOutput(0.1, 0.1); io.updateInputs(inputs);
    assertFalse(inputs.hardwareReady);
    assertEquals("load failure", inputs.status);
    assertEquals(0, inputs.commandedIntake);
    assertEquals(0, inputs.commandedShooter);
  }
}
