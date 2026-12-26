// SPDX-License-Identifier: MIT
package com.nextinnovation.team8214.subsystem.ball;

public interface BallIO extends AutoCloseable {
  final class Inputs {
    public boolean hardwareReady;
    public String status = "Not initialized";
    public double intakeVoltage;
    public double shooterVoltage;
    // Software command echoes, not measured speed or actual motor output.
    public double commandedIntake;
    public double commandedShooter;
  }

  void updateInputs(Inputs inputs);
  void setOutput(double intake, double shooter);
  void stop();
  @Override void close();
}
