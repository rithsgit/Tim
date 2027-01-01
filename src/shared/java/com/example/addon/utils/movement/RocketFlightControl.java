package com.example.addon.utils.movement;

import java.util.function.BooleanSupplier;

public final class RocketFlightControl {
    private RocketFlightControl() {}

    public static float avoidanceTurn(boolean leftClear, boolean rightClear, float previous, float limit) {
        if (!leftClear && !rightClear) return 0;
        // Positive vector Y rotation points left, but positive player yaw turns right.
        float step = Math.min(5f, limit);
        return leftClear && (!rightClear || previous <= 0) ? -step : step;
    }

    public static long boost(long lastUse, long now, long delay, BooleanSupplier tryUse) {
        return now - lastUse >= delay && tryUse.getAsBoolean() ? now : lastUse;
    }
}
