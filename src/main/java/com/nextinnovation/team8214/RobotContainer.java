// SPDX-License-Identifier: MIT

package com.nextinnovation.team8214;

import com.nextinnovation.team8214.subsystem.drive.Drive;
import com.nextinnovation.team8214.subsystem.drive.DriveConfig;
import com.nextinnovation.team8214.subsystem.drive.DriveIOFactory;
import com.nextinnovation.team8214.subsystem.drive.controller.TankDriveController;
import com.nextinnovation.team8214.subsystem.ball.Ball;
import com.nextinnovation.team8214.subsystem.ball.BallIOFactory;
import org.wpilib.driverstation.Gamepad;
import org.wpilib.driverstation.RobotState;
import org.wpilib.networktables.NetworkTable;
import org.wpilib.networktables.NetworkTableInstance;
import org.wpilib.system.DataLogManager;

public final class RobotContainer implements AutoCloseable {
  private final Gamepad driver = new Gamepad(Ports.Joystick.DRIVER);
  private final Drive drive = new Drive(DriveIOFactory.create());
  private final Ball ball = new Ball(BallIOFactory.create());
  private final TankDriveController controller = new TankDriveController();
  private final NetworkTable driverTable =
      NetworkTableInstance.getDefault().getTable("subsystem/drive/driver");
  private long commandUpdates;
  private String lastInputState = "";

  public RobotContainer() {
    drive.setDefaultCommand(
        drive.runEnd(this::updateTeleop, drive::stop).withName("Drive Xbox Dual Stick"));
    // 上层球机构：LB 吸球，RB 直射，X 定时射球，LT 吐球，B 优先停止。
    ball.setDefaultCommand(
        ball.runEnd(this::updateBall, ball::stop)
            .withName("Ball LB Intake RB Shoot X Timed Shot LT Eject B Stop"));
  }

  /**
   * 步骤一：读取手柄，把输入交给算法，再把计算结果交给底盘。
   * 该方法由底盘默认命令反复调用，不需要自己编写 while 循环。
   */
  private void updateTeleop() {
    // 记录命令更新次数，方便在诊断面板上确认控制代码是否持续运行。
    commandUpdates++;
    boolean connected = driver.isConnected();
    // 手柄断开时明确传入“未连接”，让算法返回左右零输出，避免沿用旧指令。
    if (!connected) {
      drive.setOutput(controller.update(0.0, 0.0, false, false));
      return;
    }
    // 左摇杆 Y 控前后，右摇杆 X 控车头转向。控制器负责混控，Drive 负责安全检查。
    drive.setOutput(controller.update(driver.getLeftY(), driver.getRightX(),
        true, RobotState.isTeleopEnabled()));
  }

  private void updateBall() {
    boolean connected = driver.isConnected();
    double leftTrigger = connected ? driver.getLeftTriggerAxis() : 0.0;
    ball.setControls(connected && driver.getLeftBumperButton(),
        connected && driver.getRightBumperButton(),
        connected && driver.getEastFaceButton(),
        connected && driver.getWestFaceButton(), leftTrigger, connected);
  }

  // Called outside the default command so diagnostics still work if it is not scheduled.
  public void publishDriverDiagnostics() {
    boolean connected = driver.isConnected();
    double leftY = connected ? driver.getLeftY() : 0.0;
    double rightY = connected ? driver.getRightY() : 0.0;
    double leftX = connected ? driver.getLeftX() : 0.0;
    double rightX = connected ? driver.getRightX() : 0.0;
    double leftTrigger = connected ? driver.getLeftTriggerAxis() : 0.0;
    double rightTrigger = connected ? driver.getRightTriggerAxis() : 0.0;
    boolean enabled = RobotState.isTeleopEnabled();
    boolean scheduled = drive.getDefaultCommand().isScheduled();
    driverTable.getEntry("port").setInteger(Ports.Joystick.DRIVER);
    driverTable.getEntry("connected").setBoolean(connected);
    driverTable.getEntry("name").setString(connected ? driver.getName() : "");
    driverTable.getEntry("gamepadType").setString(connected ? driver.getGamepadType().name() : "");
    int axesAvailable = connected ? driver.getAxesAvailable() : 0;
    driverTable.getEntry("axesAvailable").setInteger(axesAvailable);
    double[] rawAxes = new double[6];
    for (int axis = 0; axis < rawAxes.length; axis++) {
      if ((axesAvailable & (1 << axis)) != 0) rawAxes[axis] = driver.getRawAxis(axis);
    }
    driverTable.getEntry("rawAxes").setDoubleArray(rawAxes);
    driverTable.getEntry("leftY").setDouble(leftY);
    driverTable.getEntry("rightY").setDouble(rightY);
    driverTable.getEntry("leftX").setDouble(leftX);
    driverTable.getEntry("rightX").setDouble(rightX);
    driverTable.getEntry("leftTrigger").setDouble(leftTrigger);
    driverTable.getEntry("rightTrigger").setDouble(rightTrigger);
    driverTable.getEntry("controlMode").setString("Left Y forward/reverse / Right X steering");
    driverTable.getEntry("teleopEnabled").setBoolean(enabled);
    driverTable.getEntry("commandScheduled").setBoolean(scheduled);
    driverTable.getEntry("commandUpdates").setInteger(commandUpdates);
    boolean sticksMoved = Math.abs(leftY) > DriveConfig.STICK_DEADBAND
        || Math.abs(rightX) > DriveConfig.STICK_DEADBAND;
    String input = !connected ? "disconnected"
        : !Double.isFinite(leftY) || !Double.isFinite(rightX) ? "invalid axes"
        : sticksMoved ? "sticks moved" : "sticks centered";
    String state = "teleopEnabled=" + enabled + ", commandScheduled=" + scheduled + ", " + input;
    if (!state.equals(lastInputState)) {
      lastInputState = state;
      DataLogManager.log("DRIVE INPUT: " + state + ", leftY=" + leftY + ", rightX=" + rightX);
    }
  }

  public void stop() {
    drive.stop();
    ball.stop();
  }

  @Override
  public void close() {
    stop();
    drive.close();
    ball.close();
  }
}
