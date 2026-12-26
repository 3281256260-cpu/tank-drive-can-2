// SPDX-License-Identifier: MIT
package com.nextinnovation.team8214.subsystem.drive.controller;

import static org.junit.jupiter.api.Assertions.*;

import com.nextinnovation.team8214.subsystem.drive.DriveConfig;
import org.junit.jupiter.api.Test;

class TankDriveControllerTest {
  private static final double CAP = DriveConfig.MAX_OUTPUT;
  private static final double DEADBAND = DriveConfig.STICK_DEADBAND;
  private final TankDriveController controller = new TankDriveController();

  private TankDriveController.Output drive(double leftY, double rightX) {
    return controller.update(leftY, rightX, true, true);
  }

  private void assertOutput(double left, double right, TankDriveController.Output output) {
    assertEquals(left, output.left(), 1e-9);
    assertEquals(right, output.right(), 1e-9);
  }

  @Test
  void pushingLeftStickForwardDrivesBothSidesUpToTheConfiguredCap() {
    assertTrue(CAP > 0.0 && CAP <= 1.0);
    assertOutput(CAP, CAP, drive(-1, 0));
  }

  @Test
  void pullingLeftStickBackReversesBothSides() {
    assertOutput(-CAP, -CAP, drive(1, 0));
  }

  @Test
  void centeringBothSticksImmediatelyResetsTheCommand() {
    assertOutput(CAP, 0, drive(-1, 1));
    assertOutput(0, 0, drive(0, 0));
  }

  @Test
  void centerDeadbandRejectsDriftOnBothActiveAxes() {
    assertTrue(DEADBAND > 0.0 && DEADBAND < 1.0);
    for (double y : new double[] {-DEADBAND, 0, DEADBAND}) {
      for (double x : new double[] {-DEADBAND, 0, DEADBAND}) {
        assertOutput(0, 0, drive(y, x));
      }
    }
  }

  @Test
  void disconnectAndDisableStopRegardlessOfInputs() {
    assertOutput(0, 0, controller.update(-1, 1, false, true));
    assertOutput(0, 0, controller.update(1, -1, true, false));
  }

  @Test
  void nonFiniteActiveInputsStopBothSides() {
    for (double invalid : new double[] {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
      assertOutput(0, 0, drive(invalid, 1));
      assertOutput(0, 0, drive(-1, invalid));
    }
  }

  @Test
  void axesAreClampedToSignedRange() {
    assertOutput(CAP, CAP, drive(-100, 0));
    assertOutput(-CAP, -CAP, drive(100, 0));
    assertOutput(CAP, -CAP, drive(0, 100));
    assertOutput(-CAP, CAP, drive(0, -100));
  }

  @Test
  void deadbandRescalesRemainingTravelLinearly() {
    double midpoint = (DEADBAND + 1.0) / 2.0;
    assertOutput(CAP / 2, CAP / 2, drive(-midpoint, 0));
    assertOutput(-CAP / 2, CAP / 2, drive(0, -midpoint));
  }
}
