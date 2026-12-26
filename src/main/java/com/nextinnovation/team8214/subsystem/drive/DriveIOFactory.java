// SPDX-License-Identifier: MIT

package com.nextinnovation.team8214.subsystem.drive;

import java.util.ServiceLoader;
import org.wpilib.framework.RobotBase;
import org.wpilib.system.DataLogManager;

public final class DriveIOFactory {
  public static DriveIO create() {
    if (RobotBase.isSimulation()) {
      return new DriveIOSim();
    }
    var providers = ServiceLoader.load(DriveIOProvider.class).stream().toList();
    if (providers.isEmpty()) {
      return new DriveIOSrxCan(DriveConfig.HARDWARE);
    }
    if (providers.size() != 1) {
      DataLogManager.log("CAN DRIVE BLOCKED: exactly one verified SystemCore SRX provider required");
      return new DriveIOUnavailable();
    }
    return providers.getFirst().get().create(DriveConfig.HARDWARE);
  }

  private DriveIOFactory() {}
}
