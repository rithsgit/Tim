package com.example.addon.utils.movement;

public final class ScoutFlightSteering {
    private ScoutFlightSteering() {
    }

    public static float yaw(float current, double dx, double dz, float turnSpeed, float maxTurn) {
        float target = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float difference = (target - current) % 360.0f;
        if (difference >= 180.0f) difference -= 360.0f;
        if (difference < -180.0f) difference += 360.0f;
        float turn = Math.max(-maxTurn, Math.min(maxTurn, difference * turnSpeed));
        return current + turn;
    }
}
