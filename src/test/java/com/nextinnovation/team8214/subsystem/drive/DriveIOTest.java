// SPDX-License-Identifier: MIT

package com.nextinnovation.team8214.subsystem.drive;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class DriveIOTest {
  @Test
  void simulationEchoAndStop() {
    var io = new DriveIOSim();
    var inputs = new DriveIO.Inputs();
    io.setOutput(0.2, -0.1);
    io.updateInputs(inputs);
    assertTrue(inputs.hardwareReady);
    assertEquals(0.2, inputs.commandedLeft);
    assertEquals(-0.1, inputs.commandedRight);
    io.close();
    io.updateInputs(inputs);
    assertEquals(0.0, inputs.commandedLeft);
    assertEquals(0.0, inputs.commandedRight);
  }

  @Test
  void unavailableHardwareNeverReportsReadyOrOutput() {
    var io = new DriveIOUnavailable();
    var inputs = new DriveIO.Inputs();
    io.setOutput(1, 1);
    io.updateInputs(inputs);
    assertFalse(inputs.hardwareReady);
    assertEquals(0.0, inputs.commandedLeft);
    assertEquals(0.0, inputs.commandedRight);
  }

  @Test
  void canConfigurationMatchesDeviceList() {
    var hardware = DriveConfig.HARDWARE;
    assertEquals("can_s1", hardware.bus());
    assertEquals(0, hardware.frontLeftId());
    assertEquals(1, hardware.backLeftId());
    assertEquals(3, hardware.frontRightId());
    assertEquals(2, hardware.backRightId());
  }

  @Test
  void motorDirectionsUseBatteryEndAsRear() {
    var hardware = DriveConfig.HARDWARE;
    assertTrue(hardware.frontLeftInverted());
    assertTrue(hardware.backLeftInverted());
    assertFalse(hardware.frontRightInverted());
    assertFalse(hardware.backRightInverted());
  }
}
