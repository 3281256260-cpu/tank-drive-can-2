// SPDX-License-Identifier: MIT
package com.nextinnovation.team8214.subsystem.drive.controller;

import static org.junit.jupiter.api.Assertions.*;

import com.nextinnovation.team8214.subsystem.drive.DriveConfig;
import org.junit.jupiter.api.Test;

class ArcadeSteeringTest {
  private static final double CAP = DriveConfig.MAX_OUTPUT;
  private static final double DEADBAND = DriveConfig.STICK_DEADBAND;
  private static final double HALF = DEADBAND + (1.0 - DEADBAND) * 0.5;
  private static final double QUARTER = DEADBAND + (1.0 - DEADBAND) * 0.25;
  private final TankDriveController controller = new TankDriveController();

  private TankDriveController.Output drive(double leftY, double rightX) {
    return controller.update(leftY, rightX, true, true);
  }

  private void assertOutput(double left, double right, TankDriveController.Output output) {
    assertEquals(left, output.left(), 1e-9);
    assertEquals(right, output.right(), 1e-9);
  }

  @Test
  void rightStickAloneTurnsInPlaceBothWays() {
    assertOutput(CAP, -CAP, drive(0, 1));
    assertOutput(-CAP, CAP, drive(0, -1));
  }

  @Test
  void forwardWithSteeringScalesBothSidesByTheSameFactor() {
    assertOutput(CAP, CAP / 3, drive(-1, HALF));
    assertOutput(CAP / 3, CAP, drive(-1, -HALF));
  }

  @Test
  void rightStickPointsTheNoseInTheSameDirectionWhileReversing() {
    assertOutput(-CAP / 3, -CAP, drive(1, HALF));
    assertOutput(-CAP, -CAP / 3, drive(1, -HALF));
  }

  @Test
  void smallInputsMixWithoutRenormalizingUpToFullOutput() {
    assertOutput(0.75 * CAP, 0.25 * CAP, drive(-HALF, QUARTER));
    assertOutput(0.25 * CAP, 0.75 * CAP, drive(-HALF, -QUARTER));
  }

  @Test
  void fullForwardAndFullSteeringStayWithinTheCap() {
    assertOutput(CAP, 0, drive(-1, 1));
    assertOutput(0, CAP, drive(-1, -1));
  }

  @Test
  void allCombinationsStayWithinTheCapAndTurnTowardRightStick() {
    for (int y = -20; y <= 20; y++) {
      for (int x = -20; x <= 20; x++) {
        double rightX = x / 20.0;
        var output = drive(y / 20.0, rightX);
        assertTrue(Math.abs(output.left()) <= CAP + 1e-9);
        assertTrue(Math.abs(output.right()) <= CAP + 1e-9);
        if (Math.abs(rightX) > DEADBAND) {
          assertTrue((output.left() - output.right()) * rightX > 0);
        } else {
          assertEquals(output.left(), output.right(), 1e-9);
        }
      }
    }
  }
}
