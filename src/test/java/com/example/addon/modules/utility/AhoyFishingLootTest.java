package com.example.addon.modules.utility;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AhoyFishingLootTest {
    @Test
    void acceptsFishTreasureJunkAndJungleLoot() {
        assertTrue(AhoyFishingLoot.contains("minecraft:cod"));
        assertTrue(AhoyFishingLoot.contains("minecraft:enchanted_book"));
        assertTrue(AhoyFishingLoot.contains("minecraft:fishing_rod"));
        assertTrue(AhoyFishingLoot.contains("minecraft:potion"));
        assertTrue(AhoyFishingLoot.contains("minecraft:bamboo"));
    }

    @Test
    void rejectsNonFishingItemsAndOtherNamespaces() {
        assertFalse(AhoyFishingLoot.contains("minecraft:book"));
        assertFalse(AhoyFishingLoot.contains("minecraft:diamond"));
        assertFalse(AhoyFishingLoot.contains("other:cod"));
    }
}
