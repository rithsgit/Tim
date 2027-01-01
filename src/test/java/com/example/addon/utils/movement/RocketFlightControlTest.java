package com.example.addon.utils.movement;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RocketFlightControlTest {
    @Test
    void followsTheOpenSideAndKeepsTurningWhenBothOpen() {
        float right = RocketFlightControl.avoidanceTurn(false, true, 0, 10);
        assertEquals(5f, right);
        assertEquals(2f, RocketFlightControl.avoidanceTurn(true, true, right, 2));
        float left = RocketFlightControl.avoidanceTurn(true, false, right, 3);
        assertEquals(-3f, left);
        assertEquals(left, RocketFlightControl.avoidanceTurn(true, true, left, 3));
        assertEquals(0f, RocketFlightControl.avoidanceTurn(false, false, left, 3));
    }

    @Test
    void rejectedBoostCanRetryWithoutWaitingAnotherCooldown() {
        long last = RocketFlightControl.boost(1000, 1200, 200, () -> false);
        assertEquals(1000, last);
        last = RocketFlightControl.boost(last, 1250, 200, () -> true);
        assertEquals(1250, last);
        assertEquals(last, RocketFlightControl.boost(last, 1449, 200, () -> fail("Too early")));
        assertEquals(1450, RocketFlightControl.boost(last, 1450, 200, () -> true));
    }
}
