// SPDX-License-Identifier: MIT

package com.nextinnovation.team8214.subsystem.drive;

/** Fail-closed diagnostic IO. Does not access CAN and cannot drive any motor. */
final class DriveIOUnavailable implements DriveIO {
  @Override
  public void updateInputs(Inputs inputs) {
    inputs.hardwareReady = false;
    inputs.status = "BLOCKED: missing SystemCore Talon SRX can_s1 driver; see README";
    inputs.commandedLeft = 0.0;
    inputs.commandedRight = 0.0;
  }

  @Override
  public void setOutput(double left, double right) {}

  @Override
  public void stop() {}

  @Override
  public void close() {}
}
