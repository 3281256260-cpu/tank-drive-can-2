// SPDX-License-Identifier: MIT
package com.nextinnovation.team8214.subsystem.ball;

public final class BallConfig {
  public enum MotorController { TALON_SRX, TALON_FX }

  // SRX-driven CIM on the current car; select TALON_FX for the Kraken X60 car.
  public static final MotorController MOTOR_CONTROLLER = MotorController.TALON_SRX;
  public static final boolean SRX_INTAKE_INVERTED = false;
  public static final boolean SRX_SHOOTER_INVERTED = false;
  public static final int SRX_CURRENT_LIMIT_AMPS = 30;//SRX电机限流
  public static final int SRX_PEAK_DURATION_MS = 100;

  public static final String LOG_ROOT = "subsystem/ball";
  public static final double MAX_OUTPUT = 0.50;
  public static final double EJECT_TRIGGER_THRESHOLD = 0.50;
  // Reverse the intake path. These two outputs can be tuned independently.
  public static final double EJECT_INTAKE_SHOOTER_OUTPUT = -0.25;
  public static final double EJECT_INDEXER_OUTPUT = 0.25;

  // Initial on-robot tuning values; no speed or ball-position feedback in the X sequence.
  public static final double AUTO_SHOT_SPINUP_SECONDS = 0.60;
  public static final double AUTO_SHOT_FEED_SECONDS = 0.35;
  public static final double SUPPLY_CURRENT_LIMIT_AMPS = 20.0; // Phoenix 6 Talon FX only.
  // Watchdog for missing control updates, not a limit on intake run time.
  public static final double COMMAND_TIMEOUT_SECONDS = 0.10;


  private BallConfig() {}
}
