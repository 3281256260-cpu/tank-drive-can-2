// SPDX-License-Identifier: MIT
package com.nextinnovation.team8214.subsystem.ball;

/** Tap LB to intake or X for a timed shot. Hold RB to shoot or LT to eject. B stops both motors. */
public final class BallController {
  public enum Mode { STOP, INTAKE, SHOOT, AUTO_SPINUP, AUTO_FEED, EJECT }
  public record Output(double intake, double shooter, Mode mode) {}

  private static final double POWER = BallConfig.MAX_OUTPUT;
  private static final Output STOPPED = new Output(0.0, 0.0, Mode.STOP);
  // Verified on this robot: ID 4 stays positive, and ID 5 is negative for intake.
  private static final Output INTAKING = new Output(POWER, -POWER, Mode.INTAKE);
  private static final Output SHOOTING = new Output(POWER, POWER, Mode.SHOOT);
  private static final Output EJECTING = new Output(
      Math.clamp(BallConfig.EJECT_INTAKE_SHOOTER_OUTPUT, -POWER, POWER),
      Math.clamp(BallConfig.EJECT_INDEXER_OUTPUT, -POWER, POWER), Mode.EJECT);

  // X spins ID 4 first; only the feed phase powers the ID 5 indexer.
  private static final Output SPINNING_UP = new Output(POWER, 0.0, Mode.AUTO_SPINUP);
  private static final Output AUTO_FEEDING = new Output(POWER, POWER, Mode.AUTO_FEED);

  private Mode mode = Mode.STOP;
  private double autoPhaseEndsAt;
  private boolean lbWasDown;
  private boolean xWasDown;
  private boolean waitingForRelease = true;

  public Output update(boolean lb, boolean rb, boolean b, boolean x, boolean lt, boolean connected,
      boolean teleopEnabled, boolean hardwareReady, double now) {
    if (b || !connected || !teleopEnabled || !hardwareReady || !Double.isFinite(now)) {
      reset();
      return STOPPED;
    }
    if (waitingForRelease) {
      // Require all action controls to be released after B or a safety stop.
      if (!lb && !rb && !x && !lt) waitingForRelease = false;
      return STOPPED;
    }

    boolean lbPressed = lb && !lbWasDown;
    boolean xPressed = x && !xWasDown;
    lbWasDown = lb;
    xWasDown = x;
    if (rb) {
      mode = Mode.SHOOT; // Direct control takes over and discards any timed shot.
      return SHOOTING;
    }
    if (lt) {
      mode = Mode.EJECT;
      return EJECTING;
    }
    if (mode == Mode.AUTO_SPINUP) {
      if (now < autoPhaseEndsAt) return SPINNING_UP;
      mode = Mode.AUTO_FEED;
      autoPhaseEndsAt = now + BallConfig.AUTO_SHOT_FEED_SECONDS;
      return AUTO_FEEDING;
    }
    if (mode == Mode.AUTO_FEED) {
      if (now < autoPhaseEndsAt) return AUTO_FEEDING;
      mode = Mode.STOP;
      return STOPPED;
    }
    if (xPressed) {
      mode = Mode.AUTO_SPINUP;
      autoPhaseEndsAt = now + BallConfig.AUTO_SHOT_SPINUP_SECONDS;
      return SPINNING_UP;
    }
    if (lbPressed) mode = Mode.INTAKE;
    else if (mode == Mode.SHOOT || mode == Mode.EJECT) mode = Mode.STOP;
    return mode == Mode.INTAKE ? INTAKING : STOPPED;
  }

  void reset() {
    mode = Mode.STOP;
    autoPhaseEndsAt = 0.0;
    lbWasDown = false;
    xWasDown = false;
    waitingForRelease = true;
  }
}
