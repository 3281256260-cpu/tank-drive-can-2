// SPDX-License-Identifier: MIT
package com.nextinnovation.team8214.subsystem.drive;

/** Receive-only short-frame normalization for the pinned experimental Phoenix libraries. */
public final class PhoenixRxNormalizer {
  public static void install() {
    System.loadLibrary("CTRE_PhoenixTools");
    System.loadLibrary("PhoenixRxNormalizer");
    int error = installNative();
    if (error != 0) {
      throw new IllegalStateException("Phoenix RX normalizer installation failed: " + error);
    }
  }

  private static native int installNative();
  public static native long normalizedFrames();

  private PhoenixRxNormalizer() {}
}
