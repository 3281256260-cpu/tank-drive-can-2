// SPDX-License-Identifier: MIT

package com.nextinnovation.team8214.subsystem.drive;

import com.nextinnovation.team8214.subsystem.drive.controller.TankDriveController.Output;
import java.util.Objects;
import org.wpilib.command2.SubsystemBase;
import org.wpilib.driverstation.RobotState;
import org.wpilib.networktables.NetworkTable;
import org.wpilib.networktables.NetworkTableInstance;

public final class Drive extends SubsystemBase implements AutoCloseable {
  private final DriveIO io;
  private final DriveIO.Inputs inputs = new DriveIO.Inputs();
  private final NetworkTable table =
      NetworkTableInstance.getDefault().getTable(DriveConfig.LOG_ROOT);

  public Drive(DriveIO io) {
    this.io = Objects.requireNonNull(io);
    stop();
  }

  @Override
  public void periodic() {
    if (!RobotState.isTeleopEnabled()) {
      stop();
    }
    io.updateInputs(inputs);
    table.getEntry("hardwareReady").setBoolean(inputs.hardwareReady);
    table.getEntry("status").setString(inputs.status);
    table.getEntry("bus").setString(DriveConfig.HARDWARE.bus());
    table.getEntry("commandedLeft").setDouble(inputs.commandedLeft);
    table.getEntry("commandedRight").setDouble(inputs.commandedRight);
  }

  public void setOutput(Output output) {
    if (!RobotState.isTeleopEnabled() || !inputs.hardwareReady
        || !Double.isFinite(output.left()) || !Double.isFinite(output.right())) {
      stop();
      return;
    }
    io.setOutput(
        Math.clamp(output.left(), -DriveConfig.MAX_OUTPUT, DriveConfig.MAX_OUTPUT),
        Math.clamp(output.right(), -DriveConfig.MAX_OUTPUT, DriveConfig.MAX_OUTPUT));
  }

  public void stop() {
    io.stop();
  }

  @Override
  public void close() {
    stop();
    io.close();
  }
}
