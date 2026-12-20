package com.example.addon.utils;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GlowingRegistryTest {
    private static class First {}
    private static class Second {}

    @AfterEach
    void clearOwners() {
        GlowingRegistry.clear(First.class);
        GlowingRegistry.clear(Second.class);
    }

    @Test
    void clearingOneModulePreservesSharedAndUnrelatedOutlines() {
        GlowingRegistry.add(First.class, 1, 0xff0000);
        GlowingRegistry.add(First.class, 2, 0x00ff00);
        GlowingRegistry.add(Second.class, 1, 0x0000ff);
        GlowingRegistry.add(Second.class, 3, 0x0000ff);
        GlowingRegistry.clear(Second.class);
        assertEquals(0xffff0000, GlowingRegistry.getColor(1));
        assertTrue(GlowingRegistry.isGlowing(2));
        assertFalse(GlowingRegistry.isGlowing(3));
    }

    @Test
    void latestUpdateWinsUntilRemoved() {
        GlowingRegistry.add(First.class, 1, 0xff0000);
        GlowingRegistry.add(Second.class, 1, 0x00ff00);
        GlowingRegistry.add(First.class, 1, 0x800000ff);
        assertEquals(0x800000ff, GlowingRegistry.getColor(1));
        GlowingRegistry.remove(First.class, 1);
        assertEquals(0x00ff00, GlowingRegistry.getRgbColor(1));
        GlowingRegistry.remove(Second.class, 1);
        assertTrue(GlowingRegistry.isEmpty());
    }
}
