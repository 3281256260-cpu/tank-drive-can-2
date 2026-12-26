// SPDX-License-Identifier: MIT

package com.nextinnovation.team8214;

import org.wpilib.command2.CommandScheduler;
import org.wpilib.driverstation.DriverStation;
import org.wpilib.framework.TimedRobot;
import org.wpilib.system.DataLogManager;

public final class Robot extends TimedRobot {
  private final RobotContainer container;

  public Robot() {
    super(Config.LOOP_PERIOD_SEC);
    DataLogManager.start();
    DriverStation.startDataLog(DataLogManager.getLog());
    container = new RobotContainer();
  }

  @Override
  public void robotPeriodic() {
    CommandScheduler.getInstance().run();
    container.publishDriverDiagnostics();
  }

  @Override
  public void disabledInit() {
    container.stop();
  }

  @Override
  public void teleopInit() {
    container.stop();
  }

  @Override
  public void autonomousInit() {
    container.stop();
  }

  @Override
  public void utilityInit() {
    CommandScheduler.getInstance().cancelAll();
    container.stop();
  }

  @Override
  public void close() {
    CommandScheduler.getInstance().cancelAll();
    container.close();
    super.close();
  }
}
