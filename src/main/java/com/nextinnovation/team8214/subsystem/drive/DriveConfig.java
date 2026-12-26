// SPDX-License-Identifier: MIT

package com.nextinnovation.team8214.subsystem.drive;

import com.nextinnovation.team8214.Ports;

public final class DriveConfig {
  // Keep the chassis lifted when verifying directions or changing the output limit.
  public static final boolean ENABLE_HARDWARE_OUTPUT = true;

  public static final String LOG_ROOT = "subsystem/drive";


  public static final double MAX_OUTPUT = 0.50; // Fraction of full motor output, not measured speed.
  public static final double STICK_DEADBAND = 0.08;



  // Battery end is chassis-rear; reverse both sides from the initial lifted-test setup.
  public static final Hardware HARDWARE = new Hardware(
      Ports.Can.DRIVE_BUS,
      Ports.Can.FRONT_LEFT, Ports.Can.BACK_LEFT,
      Ports.Can.FRONT_RIGHT, Ports.Can.BACK_RIGHT,
      true, true, false, false);

  public record Hardware(
      String bus, int frontLeftId, int backLeftId, int frontRightId, int backRightId,
      boolean frontLeftInverted, boolean backLeftInverted,
      boolean frontRightInverted, boolean backRightInverted) {}

  private DriveConfig() {}
}
