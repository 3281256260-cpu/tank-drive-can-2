// SPDX-License-Identifier: MIT

package com.nextinnovation.team8214.subsystem.drive;

/**
 * Integration point for a VERIFIED SystemCore Talon SRX CAN library.
 * Implementations must select Hardware.bus(), configure all four IDs/inversions, provide a
 * watchdog, gate output on teleop-enabled state, and reject stale/offline devices.
 * Register the implementation in META-INF/services using this interface's full name.
 * No provider is bundled: the installed Phoenix 6 alpha has no Talon SRX driver.
 */
public interface DriveIOProvider {
  DriveIO create(DriveConfig.Hardware hardware);
}
