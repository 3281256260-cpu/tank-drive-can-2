// SPDX-License-Identifier: MIT
package com.nextinnovation.team8214.subsystem.ball;

import static org.junit.jupiter.api.Assertions.*;
import com.nextinnovation.team8214.Ports;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.wpilib.driverstation.Gamepad;

class BallControllerTest {
  private static final double POWER = BallConfig.MAX_OUTPUT;
  private static final BallController.Output STOPPED =
      new BallController.Output(0, 0, BallController.Mode.STOP);
  private static final BallController.Output INTAKING =
      new BallController.Output(POWER, -POWER, BallController.Mode.INTAKE);
  private static final BallController.Output SHOOTING =
      new BallController.Output(POWER, POWER, BallController.Mode.SHOOT);
  private static final BallController.Output EJECTING = new BallController.Output(
      Math.clamp(BallConfig.EJECT_INTAKE_SHOOTER_OUTPUT, -POWER, POWER),
      Math.clamp(BallConfig.EJECT_INDEXER_OUTPUT, -POWER, POWER), BallController.Mode.EJECT);
  private static final BallController.Output SPINNING_UP =
      new BallController.Output(POWER, 0, BallController.Mode.AUTO_SPINUP);
  private static final BallController.Output AUTO_FEEDING =
      new BallController.Output(POWER, POWER, BallController.Mode.AUTO_FEED);
  private final BallController controller = new BallController();

  private BallController.Output update(boolean lb, boolean rb, boolean b) {
    return update(lb, rb, b, false, 0.0);
  }

  private BallController.Output update(boolean lb, boolean rb, boolean b, boolean x, double now) {
    return controller.update(lb, rb, b, x, false, true, true, true, now);
  }

  @Test
  void allButtonAndSafetyCombinationsRespectActionPriority() {
    for (int bits = 0; bits < 256; bits++) {
      boolean lb = (bits & 1) != 0, rb = (bits & 2) != 0, b = (bits & 4) != 0;
      boolean x = (bits & 8) != 0, lt = (bits & 16) != 0;
      boolean connected = (bits & 32) != 0, enabled = (bits & 64) != 0, ready = (bits & 128) != 0;
      var fresh = new BallController();
      fresh.update(false, false, false, false, false, true, true, true, 0.0);
      var expected = b || !connected || !enabled || !ready ? STOPPED
          : rb ? SHOOTING : lt ? EJECTING : x ? SPINNING_UP : lb ? INTAKING : STOPPED;
      assertEquals(expected, fresh.update(lb, rb, b, x, lt, connected, enabled, ready, 0.0),
          "Combination " + bits);
    }
  }

  @Test
  void lbLatchesWithoutTogglingAndRbCancelsItImmediately() {
    assertEquals(STOPPED, update(false, false, false));
    assertEquals(INTAKING, update(true, false, false));
    assertEquals(INTAKING, update(false, false, false));
    assertEquals(INTAKING, update(true, false, false));
    assertEquals(SHOOTING, update(true, true, false));
    assertEquals(SHOOTING, update(true, true, false));
    assertEquals(STOPPED, update(true, false, false)); // Held LB is not a new intake request.
    assertEquals(STOPPED, update(false, false, false));
    assertEquals(INTAKING, update(true, false, false));
  }

  @Test
  void bOverridesBothBumpersAndRequiresReleaseBeforeRearming() {
    assertEquals(STOPPED, update(false, false, false));
    assertEquals(SHOOTING, update(false, true, false));
    assertEquals(STOPPED, update(true, true, true));
    assertEquals(STOPPED, update(true, true, false));
    assertEquals(STOPPED, update(true, false, false));
    assertEquals(STOPPED, update(false, false, false));
    assertEquals(SHOOTING, update(false, true, false));
    assertEquals(STOPPED, update(false, false, false));
  }

  @Test
  void xRunsOneTimedShotAndDoesNotRestoreIntakeOrQueueAnotherShot() {
    double start = 1.0;
    double spinupEnds = start + BallConfig.AUTO_SHOT_SPINUP_SECONDS;
    double feedStarts = spinupEnds + 0.01; // Feed timing starts at the actual transition.
    double feedEnds = feedStarts + BallConfig.AUTO_SHOT_FEED_SECONDS;
    assertEquals(STOPPED, update(false, false, false));
    assertEquals(INTAKING, update(true, false, false));
    assertEquals(SPINNING_UP, update(false, false, false, true, start));
    assertEquals(SPINNING_UP, update(false, false, false, false, spinupEnds - 0.001));
    assertEquals(AUTO_FEEDING, update(false, false, false, false, feedStarts));
    assertEquals(AUTO_FEEDING, update(false, false, false, true, feedEnds - 0.001));
    assertEquals(STOPPED, update(false, false, false, true, feedEnds));
    assertEquals(STOPPED, update(false, false, false, true, feedEnds + 0.02));
    assertEquals(STOPPED, update(false, false, false, false, feedEnds + 0.04));
    assertEquals(SPINNING_UP, update(false, false, false, true, feedEnds + 0.06));
  }

  @Test
  void rbImmediatelyTakesOverAndReleaseDoesNotResumeTimedShot() {
    assertEquals(STOPPED, update(false, false, false));
    assertEquals(SPINNING_UP, update(false, false, false, true, 0.0));
    assertEquals(SHOOTING, update(false, true, false, true, 0.01));
    assertEquals(STOPPED, update(false, false, false, true, 0.02));
    assertEquals(STOPPED, update(false, false, false, false, 0.03));
    assertEquals(SPINNING_UP, update(false, false, false, true, 0.04));
  }

  @Test
  void ltCancelsTimedShotAndReleaseDoesNotResumeFeeding() {
    assertEquals(STOPPED, update(false, false, false));
    assertEquals(SPINNING_UP, update(false, false, false, true, 0.0));
    assertEquals(EJECTING, controller.update(false, false, false, false, true, true, true, true, 0.01));
    assertEquals(STOPPED, update(false, false, false, false, 0.02));
    assertEquals(STOPPED, update(false, false, false, false, BallConfig.AUTO_SHOT_SPINUP_SECONDS + 0.02));
  }

  @Test
  void upperConfigurationAndButtonMappingsAreCorrect() {
    assertTrue(BallConfig.MAX_OUTPUT > 0 && BallConfig.MAX_OUTPUT <= 1);
    assertTrue(BallConfig.EJECT_TRIGGER_THRESHOLD > 0 && BallConfig.EJECT_TRIGGER_THRESHOLD <= 1);
    assertTrue(Double.isFinite(BallConfig.AUTO_SHOT_SPINUP_SECONDS)
        && BallConfig.AUTO_SHOT_SPINUP_SECONDS > 0);
    assertTrue(Double.isFinite(BallConfig.AUTO_SHOT_FEED_SECONDS)
        && BallConfig.AUTO_SHOT_FEED_SECONDS > 0);
    assertEquals("can_s1", Ports.Can.BALL_BUS);
    assertEquals(4, Ports.Can.BALL_INTAKE_SHOOTER);
    assertEquals(5, Ports.Can.BALL_INDEXER);
    assertEquals(6, new HashSet<>(List.of(Ports.Can.FRONT_LEFT, Ports.Can.BACK_LEFT,
        Ports.Can.FRONT_RIGHT, Ports.Can.BACK_RIGHT,
        Ports.Can.BALL_INTAKE_SHOOTER, Ports.Can.BALL_INDEXER)).size());
    assertEquals(9, Gamepad.Button.LEFT_BUMPER.value);
    assertEquals(10, Gamepad.Button.RIGHT_BUMPER.value);
    assertEquals(1, Gamepad.Button.EAST_FACE.value); // Xbox B
    assertEquals(2, Gamepad.Button.WEST_FACE.value); // Xbox X
  }
}
