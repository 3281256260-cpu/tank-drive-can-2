// SPDX-License-Identifier: MIT

package com.nextinnovation.team8214.subsystem.drive;

/** Hardware boundary. All percent outputs are robot-relative, before motor inversion. */
public interface DriveIO extends AutoCloseable {
  class Inputs {
    public boolean hardwareReady;
    public String status = "Not initialized";
    // Command echoes, NOT measured motor output/current/encoder values.
    public double commandedLeft;
    public double commandedRight;
  }

  void updateInputs(Inputs inputs);
  void setOutput(double left, double right);
  void stop();

  @Override
  void close();
}
