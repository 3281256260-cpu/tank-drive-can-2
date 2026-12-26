// SPDX-License-Identifier: MIT

package com.nextinnovation.team8214;

public final class Ports {
  public static final class Joystick {
    public static final int DRIVER = 0;
    private Joystick() {}
  }

  public static final class Can {
    public static final String DRIVE_BUS = "can_s1";
    public static final int FRONT_LEFT = 0;
    public static final int BACK_LEFT = 1;
    public static final int FRONT_RIGHT = 3;
    public static final int BACK_RIGHT = 2;
    public static final String BALL_BUS = "can_s1";
    public static final int BALL_INTAKE_SHOOTER = 4;//进球处
    public static final int BALL_INDEXER = 5;//存球处
    private Can() {}
  }

  private Ports() {}
}
