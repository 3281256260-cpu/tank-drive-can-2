// SPDX-License-Identifier: MIT
package com.nextinnovation.team8214.subsystem.ball;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import org.wpilib.command2.SubsystemBase;
import org.wpilib.driverstation.RobotState;
import org.wpilib.networktables.NetworkTable;
import org.wpilib.networktables.NetworkTableInstance;
import org.wpilib.system.DataLogManager;

public final class Ball extends SubsystemBase implements AutoCloseable {
  private final BallIO io;
  private final BallIO.Inputs inputs = new BallIO.Inputs();
  private final BallController controller = new BallController();
  private final BooleanSupplier teleopEnabled;
  private final DoubleSupplier clock;
  private final NetworkTable table = NetworkTableInstance.getDefault().getTable(BallConfig.LOG_ROOT);
  private BallController.Mode mode = BallController.Mode.STOP;
  private double lastUpdate = Double.NEGATIVE_INFINITY;
  private String lastStatus = "";

  public Ball(BallIO io) {
    this(io, RobotState::isTeleopEnabled, () -> System.nanoTime() * 1e-9);
  }

  // Injectable state/time for deterministic safety tests without a live Driver Station.
  Ball(BallIO io, BooleanSupplier teleopEnabled, DoubleSupplier clock) {
    this.io = Objects.requireNonNull(io);
    this.teleopEnabled = teleopEnabled;
    this.clock = clock;
    stop();
  }

  @Override
  public void periodic() {
    io.updateInputs(inputs);
    if (!teleopEnabled.getAsBoolean() || !inputs.hardwareReady
        || clock.getAsDouble() - lastUpdate > BallConfig.COMMAND_TIMEOUT_SECONDS) stop();
    table.getEntry("hardwareReady").setBoolean(inputs.hardwareReady);
    table.getEntry("status").setString(inputs.status);
    table.getEntry("mode").setString(mode.name());
    table.getEntry("intakeVoltage").setDouble(inputs.intakeVoltage);
    table.getEntry("shooterVoltage").setDouble(inputs.shooterVoltage);
    boolean neutral = mode == BallController.Mode.STOP;
    table.getEntry("commandedIntake").setDouble(neutral ? 0.0 : inputs.commandedIntake);
    table.getEntry("commandedShooter").setDouble(neutral ? 0.0 : inputs.commandedShooter);
    if (!inputs.status.equals(lastStatus)) {
      lastStatus = inputs.status;
      DataLogManager.log("BALL: " + lastStatus);
    }
  }

  public void setControls(boolean lb, boolean rb, boolean b, boolean x, boolean connected) {
    setControls(lb, rb, b, x, 0.0, connected);
  }

  public void setControls(
      boolean lb, boolean rb, boolean b, boolean x, double leftTrigger, boolean connected) {
    boolean lt = Double.isFinite(leftTrigger) && leftTrigger >= BallConfig.EJECT_TRIGGER_THRESHOLD;
    lastUpdate = clock.getAsDouble();
    var output = controller.update(lb, rb, b, x, lt, connected,
        teleopEnabled.getAsBoolean(), inputs.hardwareReady, lastUpdate);
    mode = output.mode();
    table.getEntry("lb").setBoolean(lb);
    table.getEntry("rb").setBoolean(rb);
    table.getEntry("b").setBoolean(b);
    table.getEntry("x").setBoolean(x);
    table.getEntry("lt").setBoolean(lt);
    table.getEntry("controlMode").setString(
        "Tap LB: intake / hold RB: shoot / tap X: timed shot / hold LT: eject / B: stop");
    table.getEntry("driverConnected").setBoolean(connected);
    if (mode == BallController.Mode.STOP) {
      io.stop(); // Do not reset the button history when stopped by a normal input update.
    } else {
      io.setOutput(Math.clamp(output.intake(), -BallConfig.MAX_OUTPUT, BallConfig.MAX_OUTPUT),
          Math.clamp(output.shooter(), -BallConfig.MAX_OUTPUT, BallConfig.MAX_OUTPUT));
    }
  }

  public void stop() {
    controller.reset();
    mode = BallController.Mode.STOP;
    io.stop();
  }

  @Override
  public void close() {
    stop();
    io.close();
  }
}
