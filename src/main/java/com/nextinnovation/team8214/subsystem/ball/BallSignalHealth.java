// SPDX-License-Identifier: MIT
package com.nextinnovation.team8214.subsystem.ball;

import com.ctre.phoenix6.StatusCode;

/** Narrow telemetry policy; never use this to accept configuration/control failures. */
final class BallSignalHealth {
  static boolean readable(StatusCode status) {
    // CTRE documents this warning as valid data with unreliable hardware timing.
    return status == StatusCode.OK || status == StatusCode.HwTimestampOutOfSync;
  }

  static boolean fresh(boolean timestampValid, double systemLatency) {
    return timestampValid && Double.isFinite(systemLatency)
        && systemLatency >= 0.0 && systemLatency < 0.25;
  }

  static boolean healthy(StatusCode refresh, StatusCode voltageStatus,
      StatusCode hardwareStatus, StatusCode undervoltageStatus, boolean fresh,
      double volts, boolean hardwareFault, boolean undervoltage) {
    return readable(refresh) && readable(voltageStatus) && readable(hardwareStatus)
        && readable(undervoltageStatus) && fresh && Double.isFinite(volts) && volts > 6.0
        && !hardwareFault && !undervoltage;
  }

  private BallSignalHealth() {}
}
