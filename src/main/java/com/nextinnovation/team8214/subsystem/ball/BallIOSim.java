// SPDX-License-Identifier: MIT
package com.nextinnovation.team8214.subsystem.ball;

/** Command-only simulation; also provides a locked fallback if hardware loading fails. */
public final class BallIOSim implements BallIO {
  private final boolean available;
  private final String status;
  private boolean closed;
  private double intake;
  private double shooter;

  public BallIOSim() { this(true, "Simulation: command echo only, no ball physics"); }

  BallIOSim(boolean available, String status) {
    this.available = available;
    this.status = status;
  }

  @Override
  public void updateInputs(Inputs inputs) {
    inputs.hardwareReady = available && !closed;
    inputs.status = closed ? "IO closed" : status;
    inputs.commandedIntake = intake;
    inputs.commandedShooter = shooter;
  }

  @Override
  public void setOutput(double intake, double shooter) {
    if (!available || closed || !Double.isFinite(intake) || !Double.isFinite(shooter)) {
      stop();
      return;
    }
    this.intake = Math.clamp(intake, -BallConfig.MAX_OUTPUT, BallConfig.MAX_OUTPUT);
    this.shooter = Math.clamp(shooter, -BallConfig.MAX_OUTPUT, BallConfig.MAX_OUTPUT);
  }

  @Override
  public void stop() { intake = 0.0; shooter = 0.0; }

  @Override
  public void close() { stop(); closed = true; }
}
