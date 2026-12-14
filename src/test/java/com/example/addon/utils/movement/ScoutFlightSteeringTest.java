package com.example.addon.utils.movement;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScoutFlightSteeringTest {
    @Test
    void turnsTowardTheWaypointWithConfiguredSmoothing() {
        assertEquals(72.0f, ScoutFlightSteering.yaw(90.0f, 0, 1, 0.2f, Float.POSITIVE_INFINITY), 0.001f);
        assertEquals(-90.0f, ScoutFlightSteering.yaw(0.0f, 1, 0, 1.0f, Float.POSITIVE_INFINITY), 0.001f);
    }

    @Test
    void usesTheShortestTurnAndRespectsRotationLimit() {
        assertEquals(175.0f, ScoutFlightSteering.yaw(170.0f, 0.176, -0.985, 1.0f, 5.0f), 0.001f);
        assertEquals(-175.0f, ScoutFlightSteering.yaw(-170.0f, -0.176, -0.985, 1.0f, 5.0f), 0.001f);
    }
}
