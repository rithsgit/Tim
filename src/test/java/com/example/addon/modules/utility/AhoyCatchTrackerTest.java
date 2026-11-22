package com.example.addon.modules.utility;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AhoyCatchTrackerTest {
    @Test
    void matchesOnlyNearbySpawnsAfterReeling() {
        AhoyCatchTracker tracker = new AhoyCatchTracker();
        reel(tracker, 1, 2, 3, 10, false);
        spawn(tracker, 1, 3, 2, 3, 11);
        spawn(tracker, 2, 1, 2, 3, 11);

        assertFalse(tracker.pickup(1, 12));
        assertTrue(tracker.pickup(2, 12));
        assertFalse(tracker.pickup(2, 13));
    }

    @Test
    void rejectsAmbiguousNearbyItemsAndMultipleSpawns() {
        AhoyCatchTracker tracker = new AhoyCatchTracker();
        reel(tracker, 0, 0, 0, 0, true);
        spawn(tracker, 1, 0, 0, 0, 1);
        assertFalse(tracker.pickup(1, 2));

        reel(tracker, 10, 0, 0, 3, false);
        spawn(tracker, 2, 10, 0, 0, 4);
        spawn(tracker, 3, 10, 0, 0, 4);
        assertFalse(tracker.pickup(2, 5));
        assertFalse(tracker.pickup(3, 5));
    }

    @Test
    void missingPickupDoesNotBlockLaterCatches() {
        AhoyCatchTracker tracker = new AhoyCatchTracker();
        reel(tracker, 0, 0, 0, 0, false);
        reel(tracker, 10, 0, 0, 100, false);
        spawn(tracker, 2, 10, 0, 0, 101);
        assertTrue(tracker.pickup(2, 102));
        assertFalse(tracker.pickup(1, 400));
    }

    @Test
    void rejectsOverlappingReelsAndExpiredCandidates() {
        AhoyCatchTracker tracker = new AhoyCatchTracker();
        reel(tracker, 0, 0, 0, 0, false);
        reel(tracker, 0, 0, 0, 1, false);
        spawn(tracker, 1, 0, 0, 0, 2);
        assertFalse(tracker.pickup(1, 3));

        tracker.clear();
        reel(tracker, 0, 0, 0, 0, false);
        spawn(tracker, 2, 0, 0, 0, 1);
        assertFalse(tracker.pickup(2, 301));
    }

    @Test
    void rejectsDropsWithUnrelatedVelocity() {
        AhoyCatchTracker tracker = new AhoyCatchTracker();
        reel(tracker, 0, 0, 0, 0, false);
        tracker.spawn(1, 0, 0, 0, -0.5, 0, 0, 1);
        spawn(tracker, 2, 0, 0, 0, 2);
        assertFalse(tracker.pickup(1, 3));
        assertFalse(tracker.pickup(2, 3));
    }

    @Test
    void rejectsLateOrInvalidSpawnMotion() {
        AhoyCatchTracker tracker = new AhoyCatchTracker();
        reel(tracker, 0, 0, 0, 0, false);
        spawn(tracker, 1, 0, 0, 0, 61);
        assertFalse(tracker.pickup(1, 62));

        tracker.clear();
        reel(tracker, 0, 0, 0, 0, false);
        tracker.spawn(2, 0, 0, 0, Double.NaN, 0, 0, 1);
        assertFalse(tracker.pickup(2, 2));
    }

    private static void reel(AhoyCatchTracker tracker, double x, double y, double z, long tick, boolean nearbyItems) {
        tracker.reel(x, y, z, x + 5, y, z, tick, nearbyItems);
    }

    private static void spawn(AhoyCatchTracker tracker, int id, double x, double y, double z, long tick) {
        tracker.spawn(id, x, y, z, 0.5, Math.sqrt(5) * 0.08, 0, tick);
    }
}
