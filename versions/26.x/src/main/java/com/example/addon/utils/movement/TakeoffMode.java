package com.example.addon.utils.movement;

public enum TakeoffMode {
    TargetY,
    JumpGlide;

    public boolean controlsPitch() {
        return this == TargetY;
    }

    public Float pitch(boolean automatic, float climbPitch) {
        if (automatic) return -35.0f;
        return controlsPitch() ? climbPitch : null;
    }

    public boolean completesAfterRocket() {
        return this == JumpGlide;
    }
}
