// SPDX-License-Identifier: MIT

package com.nextinnovation.team8214.subsystem.drive.controller;

import com.nextinnovation.team8214.subsystem.drive.DriveConfig;

/** Two-stick arcade control for a differential drivetrain: left Y and right X. */
public final class TankDriveController {
  // 左右两侧的电机输出比例，不是编码器测得的实际车速。
  public record Output(double left, double right) {}

  /**
   * 步骤二：将“前后动力 + 转向”混合成差速底盘的左右输出。
   * 本方法只做计算，不读取手柄、不直接操作电机，便于单独测试。
   */
  public Output update(double leftY, double rightX, boolean connected, boolean teleopEnabled) {
    // 手柄断开、非遥控使能或有效轴输入异常时，不下发动力。
    if (!connected || !teleopEnabled || !Double.isFinite(leftY) || !Double.isFinite(rightX)) {
      return new Output(0.0, 0.0);
    }

    // 标准手柄向上推时 Y 为负；换成正值代表向前。右 X 为正时车头向右转。
    double throttle = applyDeadband(-leftY);
    double steering = applyDeadband(rightX);
    double left = throttle + steering;
    double right = throttle - steering;
    // 合成值超出范围时两侧同比缩小，保留转向比例和现有输出上限。
    double scale = DriveConfig.MAX_OUTPUT / Math.max(1.0, Math.max(Math.abs(left), Math.abs(right)));
    return new Output(left * scale, right * scale);
  }

  private static double applyDeadband(double axis) {
    double value = Math.clamp(axis, -1.0, 1.0);
    double magnitude = Math.abs(value);
    double deadband = DriveConfig.STICK_DEADBAND;
    if (magnitude <= deadband) return 0.0;
    return Math.copySign((magnitude - deadband) / (1.0 - deadband), value);
  }
}
