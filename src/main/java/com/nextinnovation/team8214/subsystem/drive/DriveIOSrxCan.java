// SPDX-License-Identifier: MIT

package com.nextinnovation.team8214.subsystem.drive;

import com.ctre.phoenix.ErrorCode;
import com.ctre.phoenix.motorcontrol.ControlMode;
import com.ctre.phoenix.motorcontrol.Faults;
import com.ctre.phoenix.motorcontrol.NeutralMode;
import com.ctre.phoenix.motorcontrol.can.BaseTalon;
import com.ctre.phoenix.motorcontrol.can.MotControllerJNI;
import com.ctre.phoenix.unmanaged.Unmanaged;
import org.wpilib.driverstation.RobotState;
import org.wpilib.networktables.NetworkTableInstance;
import org.wpilib.system.DataLogManager;

/** Experimental official ARM64 Phoenix5 CCI + pinned SystemCore Alpha1 Tools integration. */
public final class DriveIOSrxCan implements DriveIO {
  private final BaseTalon[] motors = new BaseTalon[4];
  private final String[] names = {"FL", "BL", "FR", "BR"};
  private final String[] configurationErrors = {"", "", "", ""};
  private final String[] outputErrors = {"", "", "", ""};
  private final int[] firmwareVersions = new int[4];
  private String lastStatus = "";
  private boolean configured = true;
  private boolean ready;
  private boolean outputFaultLatched;
  private boolean closed;
  private double left;
  private double right;

  public DriveIOSrxCan(DriveConfig.Hardware hardware) {
    // java.library.path does not resolve ELF DT_NEEDED dependencies automatically.
    // Preload the pinned Tools library so the CCI dependency is available to the loader.
    PhoenixRxNormalizer.install();
    int[] ids = {hardware.frontLeftId(), hardware.backLeftId(),
        hardware.frontRightId(), hardware.backRightId()};
    boolean[] inverted = {hardware.frontLeftInverted(), hardware.backLeftInverted(),
        hardware.frontRightInverted(), hardware.backRightInverted()};
    // Do not factory-reset or modify persisted configuration during diagnostic-only startup.
    for (int i = 0; i < 4; i++) {
      motors[i] = new BaseTalon(ids[i], "Talon SRX", hardware.bus());
      motors[i].neutralOutput();
      if (DriveConfig.ENABLE_HARDWARE_OUTPUT) {
        motors[i].setInverted(inverted[i]);
        recordConfiguration(i, "setInverted", motors[i].getLastError());
        motors[i].setNeutralMode(NeutralMode.Brake);
        recordConfiguration(i, "setNeutralMode", motors[i].getLastError());
        recordConfiguration(i, "peakForward",
            motors[i].configPeakOutputForward(DriveConfig.MAX_OUTPUT, 100));
        recordConfiguration(i, "peakReverse",
            motors[i].configPeakOutputReverse(-DriveConfig.MAX_OUTPUT, 100));
        // BaseTalon.configSupplyCurrentLimit is a no-op. Use the SRX JNI API,
        // retaining the explicit can_s1 bus (TalonSRX's constructor has no bus argument).
        recordConfiguration(i, "disableCurrentLimit", ErrorCode.valueOf(
            MotControllerJNI.EnableCurrentLimit(motors[i].getHandle(), false)));
      }
    }
    stop();
  }

  @Override
  public void updateInputs(Inputs inputs) {
    StringBuilder problems = new StringBuilder();
    if (closed) problems.append("IO closed; ");
    if (outputFaultLatched) problems.append("output fault latched; restart after inspection; ");
    long normalizedFrames = PhoenixRxNormalizer.normalizedFrames();
    NetworkTableInstance.getDefault().getTable(DriveConfig.LOG_ROOT)
        .getEntry("rxNormalizedFrames").setInteger(normalizedFrames);
    if (normalizedFrames == 0) problems.append("RX normalizer awaiting first frame; ");
    boolean healthy = configured && !closed && !outputFaultLatched && normalizedFrames > 0;
    for (int i = 0; i < 4; i++) {
      var motor = motors[i];
      var table = NetworkTableInstance.getDefault().getTable(DriveConfig.LOG_ROOT + "/" + names[i]);
      double voltage = motor.getBusVoltage();
      ErrorCode voltageError = motor.getLastError();
      double temperature = motor.getTemperature();
      ErrorCode temperatureError = motor.getLastError();
      double current = motor.getSupplyCurrent();
      ErrorCode currentError = motor.getLastError();
      var faults = new Faults();
      ErrorCode faultsError = motor.getFaults(faults);
      String readErrors = describeError("busVoltage", voltageError)
          + describeError("temperature", temperatureError)
          + describeError("supplyCurrent", currentError)
          + describeError("faults", faultsError);
      boolean connected = readErrors.isEmpty() && Double.isFinite(voltage) && voltage > 1.0;
      healthy &= connected && !faults.HardwareFailure && !faults.UnderVoltage;
      if (!configurationErrors[i].isEmpty()) {
        problems.append(names[i]).append(" config: ").append(configurationErrors[i]);
      }
      if (!outputErrors[i].isEmpty()) {
        problems.append(names[i]).append(" output: ").append(outputErrors[i]);
      }
      if (!readErrors.isEmpty()) problems.append(names[i]).append(" read: ").append(readErrors);
      if (!Double.isFinite(voltage) || voltage <= 1.0) {
        problems.append(names[i]).append(" invalid bus voltage=").append(voltage).append("; ");
      }
      if (faults.HardwareFailure || faults.UnderVoltage) {
        problems.append(names[i]).append(" faults: ").append(faults).append("; ");
      }
      table.getEntry("configurationErrors").setString(configurationErrors[i]);
      table.getEntry("readErrors").setString(readErrors);
      table.getEntry("outputError").setString(outputErrors[i]);
      table.getEntry("connected").setBoolean(connected);
      if (connected && firmwareVersions[i] <= 0) {
        int firmware = motor.getFirmwareVersion();
        if (firmware > 0) {
          firmwareVersions[i] = firmware;
          DataLogManager.log("DRIVE " + names[i] + " firmware: "
              + (firmware >> 8) + "." + (firmware & 0xff));
        }
      }
      table.getEntry("firmwareVersion").setInteger(firmwareVersions[i]);
      table.getEntry("busVoltageVolt").setDouble(voltage);
      table.getEntry("temperatureCelsius").setDouble(temperature);
      table.getEntry("supplyCurrentAmp").setDouble(current);
      table.getEntry("faults").setString(faults.toString());
      table.getEntry("canId").setDouble(motor.getDeviceID());
    }
    ready = healthy && DriveConfig.ENABLE_HARDWARE_OUTPUT;
    if (!ready || !RobotState.isTeleopEnabled()) stop();
    inputs.hardwareReady = ready;
    inputs.status = !healthy ? "CAN BLOCKED: " + problems
        : !DriveConfig.ENABLE_HARDWARE_OUTPUT ? "CAN online; diagnostic-only, output locked"
        : "CAN ready: experimental ARM64 integration; verify lifted chassis";
    if (!inputs.status.equals(lastStatus)) {
      lastStatus = inputs.status;
      DataLogManager.log("DRIVE: " + lastStatus);
    }
    inputs.commandedLeft = left;
    inputs.commandedRight = right;
  }

  /**
   * 步骤三：把左右输出比例发送给 CAN 总线上的四个 Talon SRX 电机控制器。
   * 这里使用 PercentOutput（百分比输出），不是带编码器反馈的速度闭环控制。
   */
  @Override
  public void setOutput(double left, double right) {
    // 硬件未就绪、资源已关闭、遥控未使能或输出数值无效时，立即停车。
    // ready 由 updateInputs() 根据通信、配置、故障和硬件输出开关等状态更新。
    if (!ready || closed || !RobotState.isTeleopEnabled()
        || !Double.isFinite(left) || !Double.isFinite(right)) {
      stop();
      return;
    }
    // 硬件层再次限幅，确保发出的指令不会超过配置上限（当前为 ±0.40）。
    this.left = Math.clamp(left, -DriveConfig.MAX_OUTPUT, DriveConfig.MAX_OUTPUT);
    this.right = Math.clamp(right, -DriveConfig.MAX_OUTPUT, DriveConfig.MAX_OUTPUT);
    // Explicit short enable lease: ceases if robot loop/command updates stop.
    // 刷新 Tuner X 的短时使能许可（100 毫秒）；控制循环停止刷新后许可会到期。
    Unmanaged.feedEnable(100);
    // 数组顺序是 FL、BL、FR、BR：前两个电机属于左侧，后两个属于右侧。
    for (int i = 0; i < 4; i++) {
      // 三元表达式 i < 2 ? left : right 为每个电机选择对应侧的输出。
      // 电机安装方向的差异由构造方法中的 setInverted 配置处理。
      motors[i].set(ControlMode.PercentOutput, i < 2 ? this.left : this.right);
      // 每次下发后读取底层 API 的错误码，用于诊断；这不是实际车速反馈。
      int rawError = MotControllerJNI.GetLastError(motors[i].getHandle());
      ErrorCode error = ErrorCode.valueOf(rawError);
      String description = rawError == 0 ? "" : "PercentOutput=" + error + " (native " + rawError + "); ";
      // 只在错误状态发生变化时写日志，避免控制循环反复打印相同信息。
      if (!description.equals(outputErrors[i])) {
        outputErrors[i] = description;
        DataLogManager.log("DRIVE " + names[i] + " output: "
            + (description.isEmpty() ? "OK" : description));
      }
      // 任一电机报告输出错误，就停止全部电机并锁存故障，不自动恢复继续行驶。
      // 排查问题后需重启程序；前面已收到输出的电机也会由 stop() 停止。
      if (error != ErrorCode.OK) {
        ready = false;
        outputFaultLatched = true;
        stop();
        return;
      }
    }
  }

  private void recordConfiguration(int index, String operation, ErrorCode error) {
    configured &= error == ErrorCode.OK;
    configurationErrors[index] += describeError(operation, error);
  }

  private static String describeError(String operation, ErrorCode error) {
    return error == ErrorCode.OK ? "" : operation + "=" + error + "; ";
  }

  @Override
  public void stop() {
    left = 0.0;
    right = 0.0;
    if (!closed) for (var motor : motors) if (motor != null) motor.neutralOutput();
  }

  @Override
  public void close() {
    stop();
    if (!closed) for (var motor : motors) if (motor != null) motor.DestroyObject();
    closed = true;
  }
}
