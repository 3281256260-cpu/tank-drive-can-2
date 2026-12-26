// SPDX-License-Identifier: MIT
package com.nextinnovation.team8214.subsystem.ball;

import static org.junit.jupiter.api.Assertions.*;
import com.ctre.phoenix6.StatusCode;
import org.junit.jupiter.api.Test;

class BallSignalHealthTest {
  private boolean healthy(StatusCode[] status, boolean fresh, double volts, boolean fault, boolean uv) {
    return BallSignalHealth.healthy(status[0], status[1], status[2], status[3], fresh, volts, fault, uv);
  }

  @Test
  void onlyOkAndDocumentedTimestampWarningAreReadable() {
    for (StatusCode status : StatusCode.values()) {
      assertEquals(status == StatusCode.OK || status == StatusCode.HwTimestampOutOfSync,
          BallSignalHealth.readable(status), status.toString());
    }
  }

  @Test
  void timestampWarningIsAcceptedWithFreshHealthyData() {
    StatusCode w = StatusCode.HwTimestampOutOfSync;
    assertTrue(healthy(new StatusCode[] {w, w, w, w}, true, 12.4, false, false));
    assertTrue(healthy(new StatusCode[] {StatusCode.OK, w, StatusCode.OK, w}, true, 12.4, false, false));
  }

  @Test
  void aggregateWarningCannotHideIndividualReadFailure() {
    for (int i = 0; i < 4; i++) {
      StatusCode w = StatusCode.HwTimestampOutOfSync;
      StatusCode[] status = {w, w, w, w};
      status[i] = StatusCode.RxTimeout;
      assertFalse(healthy(status, true, 12.4, false, false));
    }
  }

  @Test
  void warningCannotBypassStaleVoltageOrHardwareFaultChecks() {
    StatusCode w = StatusCode.HwTimestampOutOfSync;
    StatusCode[] status = {w, w, w, w};
    assertFalse(healthy(status, false, 12.4, false, false));
    for (double voltage : new double[] {0, 6, Double.NaN, Double.POSITIVE_INFINITY}) {
      assertFalse(healthy(status, true, voltage, false, false));
    }
    assertFalse(healthy(status, true, 12.4, true, false));
    assertFalse(healthy(status, true, 12.4, false, true));
  }

  @Test
  void softwareTimestampMustBeValidFiniteAndRecent() {
    assertTrue(BallSignalHealth.fresh(true, 0));
    assertTrue(BallSignalHealth.fresh(true, 0.249));
    assertFalse(BallSignalHealth.fresh(false, 0));
    for (double latency : new double[] {-0.01, 0.25, 1, Double.NaN, Double.POSITIVE_INFINITY}) {
      assertFalse(BallSignalHealth.fresh(true, latency));
    }
  }
}
