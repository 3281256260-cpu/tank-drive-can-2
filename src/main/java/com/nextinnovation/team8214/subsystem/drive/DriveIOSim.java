// SPDX-License-Identifier: MIT

package com.nextinnovation.team8214.subsystem.drive;

/** Software-only command echo for testing. No simulated physics or motor telemetry is claimed. */
public final class DriveIOSim implements DriveIO {
  private double left;
  private double right;

  @Override
  public void updateInputs(Inputs inputs) {
    inputs.hardwareReady = true;
    inputs.status = "SIMULATION ONLY: command echo, not CAN hardware";
    inputs.commandedLeft = left;
    inputs.commandedRight = right;
  }

  @Override
  public void setOutput(double left, double right) {
    this.left = Double.isFinite(left) ? Math.clamp(left, -1.0, 1.0) : 0.0;
    this.right = Double.isFinite(right) ? Math.clamp(right, -1.0, 1.0) : 0.0;
  }

  @Override
  public void stop() {
    left = 0.0;
    right = 0.0;
  }

  @Override
  public void close() {
    stop();
  }
}
