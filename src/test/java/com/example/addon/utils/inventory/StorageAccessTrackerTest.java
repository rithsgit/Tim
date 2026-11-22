package com.example.addon.utils.inventory;

import org.junit.jupiter.api.Test;

import static com.example.addon.utils.inventory.StorageAccessTracker.Kind.*;
import static org.junit.jupiter.api.Assertions.*;

class StorageAccessTrackerTest {
    @Test
    void acceptsOnlyMatchingFreshPhysicalStorage() {
        StorageAccessTracker tracker = new StorageAccessTracker();
        assertFalse(tracker.opened(CHEST, 1));
        tracker.interacted(CHEST, 10);
        assertTrue(tracker.opened(CHEST, 11));
        assertFalse(tracker.opened(CHEST, 12));
        tracker.interacted(CHEST, 20);
        assertFalse(tracker.opened(SHULKER, 21));
        assertFalse(tracker.opened(CHEST, 22));
        tracker.interacted(NONE, 30);
        assertFalse(tracker.opened(CHEST, 31));
        tracker.interacted(HOPPER, 40);
        assertFalse(tracker.opened(HOPPER, 5_000_000_041L));
        tracker.interacted(DISPENSER, 50);
        tracker.clear();
        assertFalse(tracker.opened(DISPENSER, 51));
        tracker.interacted(SHULKER, 100);
        assertTrue(tracker.opened(SHULKER, 5_000_000_100L));
        tracker.interacted(HOPPER, 100);
        assertFalse(tracker.opened(HOPPER, 99));
    }
}
