// SPDX-License-Identifier: MIT
package com.nextinnovation.team8214.subsystem.drive.controller;

import static org.junit.jupiter.api.Assertions.*;

import com.nextinnovation.team8214.subsystem.drive.DriveConfig;
import org.junit.jupiter.api.Test;
import org.wpilib.driverstation.Gamepad;

class GamepadMappingTest {
  @Test
  void firstDsLayoutUsesLeftYAndRightX() {
    assertEquals(1, Gamepad.Axis.LEFT_Y.value);
    assertEquals(2, Gamepad.Axis.RIGHT_X.value);
    // LX, LY, RX, RY, LT, RT: push forward and turn right.
    double[] axes = {-1, -1, 1, -1, 1, 0};
    var output = new TankDriveController().update(
        axes[Gamepad.Axis.LEFT_Y.value], axes[Gamepad.Axis.RIGHT_X.value], true, true);
    assertEquals(DriveConfig.MAX_OUTPUT, output.left(), 1e-9);
    assertEquals(0, output.right(), 1e-9);
  }

  @Test
  void otherAxesAndTriggersCannotDriveWhenLeftYAndRightXAreCentered() {
    double[] axes = {1, 0, 0, -1, 0, 1};
    var output = new TankDriveController().update(
        axes[Gamepad.Axis.LEFT_Y.value], axes[Gamepad.Axis.RIGHT_X.value], true, true);
    assertEquals(new TankDriveController.Output(0, 0), output);
  }
}
