// SPDX-License-Identifier: MIT
package com.nextinnovation.team8214.subsystem.ball;

import com.ctre.phoenix.ErrorCode;
import com.ctre.phoenix.motorcontrol.ControlMode;
import com.ctre.phoenix.motorcontrol.Faults;
import com.ctre.phoenix.motorcontrol.NeutralMode;
import com.ctre.phoenix.motorcontrol.can.BaseTalon;
import com.ctre.phoenix.motorcontrol.can.MotControllerJNI;
import com.ctre.phoenix.unmanaged.Unmanaged;
import com.nextinnovation.team8214.Ports;
import com.nextinnovation.team8214.subsystem.drive.PhoenixRxNormalizer;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.LongSupplier;
import org.wpilib.driverstation.RobotState;
import org.wpilib.networktables.NetworkTable;
import org.wpilib.networktables.NetworkTableInstance;

/** Runs brushed CIM motors through Phoenix 5 Talon SRX on the explicit SystemCore bus. */
final class BallIOSrxCan implements BallIO {
  private static final String[] NAMES = {"intake", "shooter"};
  private static final int[] IDS = {Ports.Can.BALL_INTAKE_SHOOTER, Ports.Can.BALL_INDEXER};
  private static final int CONFIG_TIMEOUT_MS = 100;
  private static final int ENABLE_LEASE_MS = (int) (BallConfig.COMMAND_TIMEOUT_SECONDS * 1000);
  private static final double MIN_BUS_VOLTAGE = 6.0;

  // Adapter seam for exercising both-motor interlocks without CTRE JNI or a live Driver Station.
  interface Motor extends AutoCloseable {
    String configure(boolean inverted);
    Reading read();
    String setPercentOutput(double value);
    String neutralOutput();
    @Override void close();
  }

  record Reading(double voltage, boolean hardwareFailure, boolean underVoltage,
      String readErrors, String faults) {
    boolean connected() {
      return readErrors.isEmpty() && Double.isFinite(voltage) && voltage > 0.0;
    }

    boolean healthy() {
      return connected() && voltage > MIN_BUS_VOLTAGE && !hardwareFailure && !underVoltage;
    }
  }

  private final Motor[] motors;
  private final BooleanSupplier teleopEnabled;
  private final LongSupplier normalizedFrames;
  private final IntConsumer feedEnable;
  private final NetworkTable table = NetworkTableInstance.getDefault().getTable(BallConfig.LOG_ROOT);
  private final String[] configurationErrors = {"", ""};
  private final String[] outputErrors = {"", ""};
  private boolean ready;
  private boolean closed;
  private double intake;
  private double shooter;

  BallIOSrxCan() {
    this(openMotors(), RobotState::isTeleopEnabled, PhoenixRxNormalizer::normalizedFrames,
        Unmanaged::feedEnable);
  }

  BallIOSrxCan(Motor[] motors, BooleanSupplier teleopEnabled, LongSupplier normalizedFrames,
      IntConsumer feedEnable) {
    this.motors = motors;
    this.teleopEnabled = teleopEnabled;
    this.normalizedFrames = normalizedFrames;
    this.feedEnable = feedEnable;
    try {
      stop();
      configurationErrors[0] = motors[0].configure(BallConfig.SRX_INTAKE_INVERTED);
      configurationErrors[1] = motors[1].configure(BallConfig.SRX_SHOOTER_INVERTED);
    } catch (RuntimeException | LinkageError error) {
      try {
        close();
      } catch (RuntimeException | LinkageError cleanupError) {
        error.addSuppressed(cleanupError);
      }
      throw error;
    }
  }

  private static Motor[] openMotors() {
    PhoenixRxNormalizer.install();
    var intake = new SrxMotor(IDS[0]);
    try {
      return new Motor[] {intake, new SrxMotor(IDS[1])};
    } catch (RuntimeException | LinkageError error) {
      try {
        try {
          intake.neutralOutput();
        } finally {
          intake.close();
        }
      } catch (RuntimeException | LinkageError cleanupError) {
        error.addSuppressed(cleanupError);
      }
      throw error;
    }
  }

  @Override
  public void updateInputs(Inputs inputs) {
    StringBuilder problems = new StringBuilder();
    long frames = closed ? 0 : normalizedFrames.getAsLong();
    table.getEntry("rxNormalizedFrames").setInteger(frames);
    if (closed) problems.append("IO closed; ");
    else if (frames == 0) problems.append("RX normalizer awaiting first frame; ");
    boolean healthy = !closed && frames > 0;
    if (!closed) {
      for (int i = 0; i < motors.length; i++) {
        var reading = motors[i].read();
        var motorTable = table.getSubTable(NAMES[i]);
        motorTable.getEntry("canId").setInteger(IDS[i]);
        motorTable.getEntry("connected").setBoolean(reading.connected());
        motorTable.getEntry("busVoltageVolt").setDouble(reading.voltage());
        motorTable.getEntry("configurationErrors").setString(configurationErrors[i]);
        motorTable.getEntry("readErrors").setString(reading.readErrors());
        motorTable.getEntry("faults").setString(reading.faults());
        if (i == 0) inputs.intakeVoltage = reading.voltage();
        else inputs.shooterVoltage = reading.voltage();
        healthy &= configurationErrors[i].isEmpty() && reading.healthy();
        if (!configurationErrors[i].isEmpty()) {
          problems.append(label(i)).append(" config: ").append(configurationErrors[i]);
        }
        if (!reading.healthy()) {
          problems.append(label(i)).append(" status: ").append(reading.readErrors())
              .append("voltage=").append(reading.voltage())
              .append(" faults=").append(reading.faults()).append("; ");
        }
      }
    }
    ready = healthy && outputErrors[0].isEmpty() && outputErrors[1].isEmpty();
    if (!ready || !teleopEnabled.getAsBoolean()) stop();
    for (int i = 0; i < motors.length; i++) {
      table.getSubTable(NAMES[i]).getEntry("outputError").setString(outputErrors[i]);
      if (!outputErrors[i].isEmpty()) {
        problems.append(label(i)).append(" output: ").append(outputErrors[i]);
      }
    }
    inputs.hardwareReady = ready;
    inputs.status = ready ? "Talon SRX ready: " + label(0) + " / " + label(1)
        : "BALL BLOCKED: " + problems;
    inputs.commandedIntake = intake;
    inputs.commandedShooter = shooter;
  }

  @Override
  public void setOutput(double intake, double shooter) {
    if (!ready || closed || !teleopEnabled.getAsBoolean()
        || !Double.isFinite(intake) || !Double.isFinite(shooter)
        || (intake == 0.0 && shooter == 0.0)) {
      stop();
      return;
    }
    this.intake = Math.clamp(intake, -BallConfig.MAX_OUTPUT, BallConfig.MAX_OUTPUT);
    this.shooter = Math.clamp(shooter, -BallConfig.MAX_OUTPUT, BallConfig.MAX_OUTPUT);
    // Phoenix 5 uses the same short global lease as the drivetrain. Ball.periodic independently
    // neutralizes these two devices on a missing command even if the drive is still feeding it.
    feedEnable.accept(ENABLE_LEASE_MS);
    for (int i = 0; i < motors.length; i++) {
      String error = motors[i].setPercentOutput(i == 0 ? this.intake : this.shooter);
      if (!error.isEmpty()) {
        latchOutputError(i, error);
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
        String error = motors[i].neutralOutput();
        if (!error.isEmpty()) latchOutputError(i, error);
      }
    }
  }

  private void latchOutputError(int index, String error) {
    if (outputErrors[index].isEmpty()) outputErrors[index] = error + "latched until restart; ";
    ready = false;
  }

  @Override
  public void close() {
    if (closed) return;
    try {
      stop();
    } finally {
      closed = true;
      ready = false;
      try {
        motors[0].close();
      } finally {
        motors[1].close();
      }
    }
  }

  private static String label(int index) {
    return NAMES[index] + " ID" + IDS[index];
  }

  private static String describe(String operation, int code) {
    return code == 0 ? "" : operation + "=" + ErrorCode.valueOf(code) + " (native " + code + "); ";
  }

  private static final class SrxMotor implements Motor {
    private final BaseTalon motor;

    SrxMotor(int id) {
      // TalonSRX(int) does not accept a bus name. Keep the tested BaseTalon/JNI path.
      motor = new BaseTalon(id, "Talon SRX", Ports.Can.BALL_BUS);
    }

    @Override
    public String configure(boolean inverted) {
      motor.setInverted(inverted);
      StringBuilder errors = new StringBuilder(lastError("setInverted"));
      motor.setNeutralMode(NeutralMode.Brake);
      errors.append(lastError("setNeutralMode"));
      // Apply the new target immediately even if a ramp was previously configured in Tuner.
      errors.append(describe("openLoopRamp", motor.configOpenloopRamp(0.0, CONFIG_TIMEOUT_MS).value));
      errors.append(describe("peakForward", motor.configPeakOutputForward(
          BallConfig.MAX_OUTPUT, CONFIG_TIMEOUT_MS).value));
      errors.append(describe("peakReverse", motor.configPeakOutputReverse(
          -BallConfig.MAX_OUTPUT, CONFIG_TIMEOUT_MS).value));
      // BaseTalon.configSupplyCurrentLimit is a no-op on Phoenix 5. Use the actual SRX controls.
      long handle = motor.getHandle();
      errors.append(describe("continuousCurrent", MotControllerJNI.ConfigContinuousCurrentLimit(
          handle, BallConfig.SRX_CURRENT_LIMIT_AMPS, CONFIG_TIMEOUT_MS)));
      errors.append(describe("peakCurrent", MotControllerJNI.ConfigPeakCurrentLimit(
          handle, BallConfig.SRX_CURRENT_LIMIT_AMPS, CONFIG_TIMEOUT_MS)));
      errors.append(describe("peakCurrentDuration", MotControllerJNI.ConfigPeakCurrentDuration(
          handle, BallConfig.SRX_PEAK_DURATION_MS, CONFIG_TIMEOUT_MS)));
      errors.append(describe("enableCurrentLimit", MotControllerJNI.EnableCurrentLimit(handle, true)));
      return errors.toString();
    }

    @Override
    public Reading read() {
      double voltage = motor.getBusVoltage();
      String voltageError = lastError("busVoltage");
      var faults = new Faults();
      motor.getFaults(faults);
      return new Reading(voltage, faults.HardwareFailure, faults.UnderVoltage,
          voltageError + lastError("faults"), faults.toString());
    }

    @Override
    public String setPercentOutput(double value) {
      motor.set(ControlMode.PercentOutput, value);
      return lastError("PercentOutput");
    }

    @Override
    public String neutralOutput() {
      motor.neutralOutput();
      return lastError("neutralOutput");
    }

    private String lastError(String operation) {
      return describe(operation, MotControllerJNI.GetLastError(motor.getHandle()));
    }

    @Override
    public void close() {
      motor.DestroyObject();
    }
  }
}
