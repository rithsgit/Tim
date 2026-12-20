package com.example.addon.hud;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HudVisibilityTest {
    @Test
    void emptyCountsCanBeHiddenWithoutHidingEditorPreviewsOrDisabledCategories() {
        assertFalse(HudVisibility.showCount(true, true, false, 0));
        assertTrue(HudVisibility.showCount(true, true, false, 2));
        assertTrue(HudVisibility.showCount(true, false, false, 0));
        assertTrue(HudVisibility.showCount(true, true, true, 0));
        assertFalse(HudVisibility.showCount(false, true, true, 2));
    }

    @Test
    void inactiveModulesCanBeHiddenWithoutHidingEditorPreviews() {
        assertFalse(HudVisibility.showModule(false, true, false));
        assertTrue(HudVisibility.showModule(true, true, false));
        assertTrue(HudVisibility.showModule(false, false, false));
        assertTrue(HudVisibility.showModule(false, true, true));
    }
}
