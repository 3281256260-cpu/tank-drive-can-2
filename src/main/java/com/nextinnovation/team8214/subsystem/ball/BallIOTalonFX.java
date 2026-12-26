// SPDX-License-Identifier: MIT
package com.nextinnovation.team8214.subsystem.ball;

import com.ctre.phoenix6.BaseStatusSignal;
import com.ctre.phoenix6.CANBus;
import com.ctre.phoenix6.StatusCode;
import com.ctre.phoenix6.configs.CurrentLimitsConfigs;
import com.ctre.phoenix6.configs.MotorOutputConfigs;
import com.ctre.phoenix6.controls.DutyCycleOut;
import com.ctre.phoenix6.controls.NeutralOut;
import com.ctre.phoenix6.hardware.TalonFX;
import com.ctre.phoenix6.signals.InvertedValue;
import com.ctre.phoenix6.signals.NeutralModeValue;
import com.nextinnovation.team8214.Ports;
import org.wpilib.driverstation.RobotState;
import org.wpilib.networktables.NetworkTableInstance;

/** Kraken X60 uses its integrated Talon FX/Phoenix 6, not the drive SRX API. */
public final class BallIOTalonFX implements BallIO {
  private final TalonFX[] motors = new TalonFX[2];
  private final String[] names = {
      "intake ID" + Ports.Can.BALL_INTAKE_SHOOTER, "shooter ID" + Ports.Can.BALL_INDEXER};
  private final DutyCycleOut request = new DutyCycleOut(0).withEnableFOC(false);
  private final NeutralOut neutral = new NeutralOut();
  private String configurationErrors = "";
  private String outputFault = "";
  private boolean ready;
  private boolean closed;
  private double intake;
  private double shooter;

  public BallIOTalonFX() {
    try {
      CANBus bus = new CANBus(Ports.Can.BALL_BUS);
      motors[0] = new TalonFX(Ports.Can.BALL_INTAKE_SHOOTER, bus);
      motors[1] = new TalonFX(Ports.Can.BALL_INDEXER, bus);
      for (int i = 0; i < motors.length; i++) {
        checkConfiguration(i, "neutral", motors[i].setControl(neutral));
        var output = new MotorOutputConfigs();
        output.Inverted = InvertedValue.CounterClockwise_Positive;
        output.NeutralMode = NeutralModeValue.Brake;
        output.PeakForwardDutyCycle = BallConfig.MAX_OUTPUT;
        output.PeakReverseDutyCycle = -BallConfig.MAX_OUTPUT;
        checkConfiguration(i, "motorOutput", motors[i].getConfigurator().apply(output, 0.1));
        var current = new CurrentLimitsConfigs();
        current.SupplyCurrentLimitEnable = true;
        current.SupplyCurrentLimit = BallConfig.SUPPLY_CURRENT_LIMIT_AMPS;
        checkConfiguration(i, "currentLimits", motors[i].getConfigurator().apply(current, 0.1));
        checkConfiguration(i, "statusFrequency", BaseStatusSignal.setUpdateFrequencyForAll(50.0,
            motors[i].getSupplyVoltage(false), motors[i].getFault_Hardware(false),
            motors[i].getFault_Undervoltage(false)));
        motors[i].setExpiration(BallConfig.COMMAND_TIMEOUT_SECONDS);
        motors[i].setSafetyEnabled(true);
      }
    } catch (RuntimeException | LinkageError error) {
      close();
      throw error;
    }
  }

  private void checkConfiguration(int i, String operation, StatusCode status) {
    if (!status.isOK()) configurationErrors += names[i] + " " + operation + "=" + status + "; ";
  }

  @Override
  public void updateInputs(Inputs inputs) {
    StringBuilder problems = new StringBuilder(configurationErrors).append(outputFault);
    if (closed) problems.append("IO closed; ");
    boolean healthy = !closed && configurationErrors.isEmpty() && outputFault.isEmpty();
    if (!closed) {
      for (int i = 0; i < motors.length; i++) {
        var voltage = motors[i].getSupplyVoltage(false);
        var hardwareFault = motors[i].getFault_Hardware(false);
        var undervoltage = motors[i].getFault_Undervoltage(false);
        StatusCode status = BaseStatusSignal.refreshAll(voltage, hardwareFault, undervoltage);
        double volts = voltage.getValueAsDouble();
        boolean fresh = systemFresh(voltage) && systemFresh(hardwareFault) && systemFresh(undervoltage);
        boolean motorHealthy = BallSignalHealth.healthy(status, voltage.getStatus(),
            hardwareFault.getStatus(), undervoltage.getStatus(), fresh, volts,
            hardwareFault.getValue(), undervoltage.getValue());
        var motorTable = NetworkTableInstance.getDefault().getTable(
            BallConfig.LOG_ROOT + (i == 0 ? "/intake" : "/shooter"));
        motorTable.getEntry("refreshStatus").setString(status.toString());
        motorTable.getEntry("voltageStatus").setString(voltage.getStatus().toString());
        motorTable.getEntry("hardwareStatus").setString(hardwareFault.getStatus().toString());
        motorTable.getEntry("undervoltageStatus").setString(undervoltage.getStatus().toString());
        motorTable.getEntry("systemTimestampFresh").setBoolean(fresh);
        motorTable.getEntry("timestampWarning").setBoolean(
            status == StatusCode.HwTimestampOutOfSync
                || voltage.getStatus() == StatusCode.HwTimestampOutOfSync
                || hardwareFault.getStatus() == StatusCode.HwTimestampOutOfSync
                || undervoltage.getStatus() == StatusCode.HwTimestampOutOfSync);
        healthy &= motorHealthy;
        if (!motorHealthy) problems.append(names[i]).append(" status=").append(status)
            .append(" signals=").append(voltage.getStatus()).append("/")
            .append(hardwareFault.getStatus()).append("/").append(undervoltage.getStatus())
            .append(" fresh=").append(fresh).append(" voltage=").append(volts)
            .append(" hardwareFault=").append(hardwareFault.getValue())
            .append(" undervoltage=").append(undervoltage.getValue()).append("; ");
        if (i == 0) inputs.intakeVoltage = volts;
        else inputs.shooterVoltage = volts;
      }
    }
    ready = healthy;
    if (!ready || !RobotState.isTeleopEnabled()) stop();
    inputs.hardwareReady = ready;
    inputs.status = ready
        ? "Kraken ready: " + names[0] + " / " + names[1] + "; verify empty rollers"
        : "BALL BLOCKED: " + problems;
    inputs.commandedIntake = intake;
    inputs.commandedShooter = shooter;
  }

  private static boolean systemFresh(BaseStatusSignal signal) {
    var timestamp = signal.getAllTimestamps().getSystemTimestamp();
    return BallSignalHealth.fresh(timestamp.isValid(), timestamp.getLatency());
  }

  @Override
  public void setOutput(double intake, double shooter) {
    if (!ready || closed || !RobotState.isTeleopEnabled()
        || !Double.isFinite(intake) || !Double.isFinite(shooter)) {
      stop();
      return;
    }
    this.intake = Math.clamp(intake, -BallConfig.MAX_OUTPUT, BallConfig.MAX_OUTPUT);
    this.shooter = Math.clamp(shooter, -BallConfig.MAX_OUTPUT, BallConfig.MAX_OUTPUT);
    for (int i = 0; i < motors.length; i++) {
      StatusCode status = motors[i].setControl(request.withOutput(i == 0 ? this.intake : this.shooter));
      if (!status.isOK()) {
        outputFault = names[i] + " output=" + status + "; latched until restart; ";
        ready = false;
        stop();
        return;
      }
    }
  }

  @Override
  public void stop() {
    intake = 0.0;
    shooter = 0.0;
    if (!closed) {
      for (int i = 0; i < motors.length; i++) {
        if (motors[i] == null) continue;
        StatusCode status = motors[i].setControl(neutral);
        if (!status.isOK()) {
          outputFault = names[i] + " stop=" + status + "; latched until restart; ";
          ready = false;
        }
      }
    }
  }

  @Override
  public void close() {
    stop();
    if (!closed) for (var motor : motors) if (motor != null) motor.close();
    closed = true;
    ready = false;
  }
}
