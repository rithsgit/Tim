package com.example.addon.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ContainerOpenTrackerTest {
    private static final ContainerMemory.Key KEY = new ContainerMemory.Key("server", "overworld", 1, 2, 3);

    @Test
    void onlyConfirmsTheMatchingRecentInteractionOnce() {
        ContainerOpenTracker<String> tracker = new ContainerOpenTracker<>();
        tracker.interacted(KEY, "chest", "chest-screen", 100);
        assertEquals(KEY, tracker.opened("server", "overworld", "chest", "chest-screen", 5_000_000_100L));
        assertNull(tracker.opened("server", "overworld", "chest", "chest-screen", 101));
        tracker.interacted(KEY, "chest", "chest-screen", 100);
        assertNull(tracker.opened("server", "overworld", "chest", "chest-screen", 5_000_000_101L));
        tracker.interacted(KEY, "chest", "chest-screen", 100);
        assertNull(tracker.opened("server", "overworld", "chest", "chest-screen", 99));
    }

    @Test
    void rejectsUnrelatedScreensWorldsAndReplacedBlocks() {
        ContainerOpenTracker<String> tracker = new ContainerOpenTracker<>();
        tracker.interacted(KEY, "chest", "chest-screen", 100);
        assertNull(tracker.opened("server", "overworld", "chest", "hopper-screen", 101));
        tracker.interacted(KEY, "chest", "chest-screen", 100);
        assertNull(tracker.opened("other", "overworld", "chest", "chest-screen", 101));
        tracker.interacted(KEY, "chest", "chest-screen", 100);
        assertNull(tracker.opened("server", "nether", "chest", "chest-screen", 101));
        tracker.interacted(KEY, "chest", "chest-screen", 100);
        assertNull(tracker.opened("server", "overworld", "barrel", "chest-screen", 101));
        tracker.interacted(KEY, "chest", "chest-screen", 100);
        tracker.clear();
        assertNull(tracker.opened("server", "overworld", "chest", "chest-screen", 101));
    }
}
