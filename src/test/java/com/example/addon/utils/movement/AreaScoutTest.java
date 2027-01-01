package com.example.addon.utils.movement;

import java.util.BitSet;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AreaScoutTest {
    private static final AreaScout.Area ORIGIN = new AreaScout.Area(0, 0);

    private static BitSet mapped() {
        BitSet bits = new BitSet(1024);
        bits.set(0, 1024);
        return bits;
    }

    @Test
    void checksCoverageAgainstTheWholeAreaWithoutRoundingUp() {
        var scout = new AreaScout(ORIGIN);
        var partial = mapped();
        partial.clear(0, 15 * 32 + 1);
        AreaScout.Coverage coverage = (x, z, request) -> x == 0 && z == 0 ? partial : mapped();
        scout.update(coverage, 8, 8, 0, 0);
        assertTrue(scout.indexed());
        assertEquals(2124, scout.mapped());
        assertFalse(scout.goalReached(85));

        partial.set(15 * 32);
        scout.update(coverage, 8, 8, 0, 5);
        assertEquals(2125, scout.mapped());
        assertTrue(scout.goalReached(85));
        assertTrue(scout.goalReached(80));
        assertFalse(scout.complete());
    }

    @Test
    void followsTheOpenEdgeAcrossARegionSeamInsteadOfAnIsolatedHole() {
        var scout = new AreaScout(ORIGIN);
        BitSet west = mapped();
        west.clear(10 * 32 + 30);
        AreaScout.Coverage coverage = (x, z, request) -> x >= 0 ? new BitSet() : z == 0 ? west : mapped();
        scout.update(coverage, -40, 168, 0, 0, 6);
        assertEquals(0, scout.target().x());
        assertTrue(scout.target().z() > 10);
        assertTrue(scout.playerMapped());

        var wider = new AreaScout(ORIGIN);
        wider.update(coverage, -40, 168, 0, 0, 12);
        assertEquals(0, wider.target().x());
        assertTrue(wider.target().z() > scout.target().z());
    }

    @Test
    void frontierStillFinishesAnIsolatedGapAtTheAreaBoundary() {
        var scout = new AreaScout(ORIGIN);
        BitSet edge = mapped();
        edge.clear(24 * 32 + 24);
        edge.clear(24 * 32 + 25); // Outside the square, but in the same Xaero region.
        AreaScout.Coverage coverage = (x, z, request) -> x == 0 && z == 0 ? edge : mapped();
        scout.update(coverage, 392, 392, 0, 0, 8);
        assertEquals(new AreaScout.Target(24, 24), scout.target());
        assertEquals(2499, scout.mapped());
        edge.set(24 * 32 + 24);
        scout.update(coverage, 392, 392, 0, 5, 8);
        assertTrue(scout.complete());
        assertNull(scout.target());
    }

    @Test
    void measuresLoadedReachAndRecoversFromSustainedLoadingDelays() {
        var conditions = new ScoutConditions();
        ScoutConditions.Loaded terrain = (x, z) -> Math.abs(x) <= 7 && z >= -7 && z <= 1;
        conditions.measure(terrain, 0, 0, 16);
        assertEquals(7, conditions.radius());
        conditions.checkProgress(terrain, 0, 0, 0, true, 0);
        conditions.checkProgress(terrain, 0, 0, 0, true, 35);
        assertFalse(conditions.delayed());
        conditions.checkProgress(terrain, 0, 0, 0, true, 40);
        assertTrue(conditions.delayed());
        conditions.checkProgress(terrain, 0, 0, 180, true, 45);
        assertFalse(conditions.delayed());
        conditions.measure(terrain, 0, 0, 4);
        assertEquals(4, conditions.radius());
        conditions.checkProgress(terrain, 0, 0, 180, false, 50);
        conditions.checkProgress(terrain, 0, 0, 180, false, 90);
        assertTrue(conditions.delayed());
    }

    @Test
    void clipsPartialRegionsToExactlyFiftyChunksPerSide() {
        var area = new AreaScout.Area(-256, 256);
        assertEquals(50, area.maxX() - area.minX() + 1);
        assertEquals(50, area.maxZ() - area.minZ() + 1);
        assertEquals(-656, area.minX() * 16);
        assertEquals(144, (area.maxX() + 1) * 16);
        assertTrue(area.contains(area.minX(), area.maxZ()));
        assertFalse(area.contains(area.minX() - 1, area.maxZ()));
        assertFalse(area.contains(area.maxX(), area.maxZ() + 1));
        var scout = new AreaScout(area);
        scout.update((x, z, request) -> mapped(), -256, 256, 0, 0);
        assertEquals(2500, scout.mapped());
        assertTrue(scout.complete());
        assertNull(scout.target());
    }

    @Test
    void prefersLocalGapAndRetargetsWhenMappedBeforeArrival() {
        var scout = new AreaScout(ORIGIN);
        var nearby = mapped();
        nearby.clear(10 * 32 + 5);
        nearby.clear(22 * 32 + 5);
        AreaScout.Coverage coverage = (x, z, request) -> x == 0 && z == 0 ? nearby : mapped();
        scout.update(coverage, 88, 8, 0, 0);
        assertEquals(new AreaScout.Target(5, 10), scout.target());
        nearby.set(10 * 32 + 5);
        scout.update(coverage, 88, 24, 0, 5);
        assertEquals(new AreaScout.Target(5, 22), scout.target());
    }

    @Test
    void pendingSavedRegionIsNotUnexploredAndDoesNotCauseLongJump() {
        var scout = new AreaScout(ORIGIN);
        scout.update((x, z, request) -> x == -1 && z == -1 ? null : new BitSet(), -120, -120, 0, 0);
        assertNull(scout.target());
        var region = mapped();
        region.clear(24 * 32 + 25);
        scout.update((x, z, request) -> x == -1 && z == -1 ? region : new BitSet(), -120, -120, 0, 5);
        assertEquals(new AreaScout.Target(-7, -8), scout.target());
    }

    @Test
    void skippedOrStalledTargetsAreNotCountedAsExplored() {
        var scout = new AreaScout(ORIGIN);
        AreaScout.Coverage empty = (x, z, request) -> new BitSet();
        scout.update(empty, 8, 8, 0, 0);
        var first = scout.target();
        scout.skip(0);
        scout.update(empty, 8, 8, 0, 5);
        var second = scout.target();
        assertNotEquals(first, second);
        scout.update(empty, 8, 8, 0, 310);
        assertNotEquals(second, scout.target());
        assertEquals(0, scout.mapped());
        scout.skip(1200);
        scout.update(empty, 8, 8, 0, 1200);
        assertEquals(first, scout.target());
    }
}
