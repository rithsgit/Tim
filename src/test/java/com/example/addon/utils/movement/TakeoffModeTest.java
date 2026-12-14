package com.example.addon.utils.movement;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TakeoffModeTest {
    @Test
    void automaticJumpGlideAimsAlongTheClimb() {
        assertEquals(-35.0f, TakeoffMode.JumpGlide.pitch(true, -60.0f).floatValue());
    }

    @Test
    void manualTakeoffKeepsItsExistingPitchBehavior() {
        assertNull(TakeoffMode.JumpGlide.pitch(false, -35.0f));
        assertEquals(-35.0f, TakeoffMode.TargetY.pitch(false, -35.0f).floatValue());
    }

}
