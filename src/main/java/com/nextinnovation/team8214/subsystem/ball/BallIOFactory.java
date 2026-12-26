// SPDX-License-Identifier: MIT
package com.nextinnovation.team8214.subsystem.ball;

import org.wpilib.framework.RobotBase;
import org.wpilib.system.DataLogManager;

public final class BallIOFactory {
  public static BallIO create() {
    if (RobotBase.isSimulation()) return new BallIOSim();
    try {
      return switch (BallConfig.MOTOR_CONTROLLER) {
        case TALON_SRX -> new BallIOSrxCan();
        case TALON_FX -> new BallIOTalonFX();
      };
    } catch (RuntimeException | LinkageError error) {
      String status = BallConfig.MOTOR_CONTROLLER + " startup failed; upper mechanism locked: " + error;
      DataLogManager.log("BALL: " + status);
      return new BallIOSim(false, status);
    }
  }

  private BallIOFactory() {}
}
