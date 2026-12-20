package com.example.addon.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PingTrackerTest {
    @Test
    void resumedPingsDoNotReviveExpiredSamples() {
        var samples = new PingTracker.Samples();
        samples.add(1000, 300);
        samples.add(2000, 200);
        assertEquals(-1, samples.average(9000));
        samples.add(9000, 40);
        assertEquals(40, samples.average(9000));
    }

    @Test
    void samplesExpireIndividuallyAndClearOnReset() {
        var samples = new PingTracker.Samples();
        samples.add(1000, 100);
        samples.add(2000, 40);
        assertEquals(70, samples.average(7000));
        assertEquals(40, samples.average(7001));
        samples.clear();
        assertEquals(-1, samples.average(7001));
        samples.add(7002, 0);
        assertEquals(0, samples.average(7002));
    }
}
