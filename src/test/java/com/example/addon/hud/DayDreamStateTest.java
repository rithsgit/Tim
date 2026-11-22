package com.example.addon.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DayDreamStateTest {
    @Test
    void waitsForIdleAndPlaysOnlyOnceUntilNewInput() {
        DayDreamState state = new DayDreamState();
        state.reset(100, 10);
        assertFalse(state.ready(109, 10));
        assertTrue(state.ready(110, 10));
        state.start(110);
        assertFalse(state.ready(1000, 10));
        assertTrue(state.observeInput(1000, 11, false));
        assertFalse(state.ready(1009, 10));
        assertTrue(state.ready(1010, 10));
    }

    @Test
    void heldInputContinuouslyRestartsTheIdlePeriod() {
        DayDreamState state = new DayDreamState();
        state.reset(100, 10);
        assertTrue(state.observeInput(110, 10, true));
        assertTrue(state.observeInput(120, 10, true));
        assertFalse(state.observeInput(121, 10, false));
        assertFalse(state.ready(129, 10));
        assertTrue(state.ready(130, 10));
    }

    @Test
    void alternatesFramesAtHalfSecondBoundaries() {
        DayDreamState state = new DayDreamState();
        state.start(100);
        assertFalse(state.secondFrame(500_000_099L));
        assertTrue(state.secondFrame(500_000_100L));
        assertFalse(state.secondFrame(1_000_000_100L));
    }
}
