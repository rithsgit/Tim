package com.example.addon.utils.movement;

import com.example.addon.modules.movement.RocketPilot.FlightPattern;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FlightMarkersTest {
    private final FlightMarkers markers = new FlightMarkers(message -> fail(message));

    @Test
    void departureReportsOnlyRoundedHorizontalDistanceRegardlessOfLocation() {
        var first = MapApproach.start(-12500, 7830, FlightPattern.AreaScout, false);
        var second = MapApproach.start(9000, -4000, FlightPattern.Manual, false);
        String message = first.departureMessage(-12530, 7789);
        assertEquals("Flying towards waypoint, Aprox 51 blocks away.", message);
        assertEquals(message, second.departureMessage(9030, -3959));
    }

    @Test
    void gridUsesTheRememberedPatternWithoutChangingOtherActions() {
        assertEquals(FlightPattern.Grid, MapApproach.start(20, 10, FlightPattern.Grid, false).destination());
        var circle = MapApproach.start(20, 10, FlightPattern.Grid, true);
        assertEquals(FlightPattern.Circle, circle.destination());
        markers.approach(circle);
        assertEquals("#", markers.target().symbol());
        for (var action : new FlightPattern[] {FlightPattern.Manual, FlightPattern.Drunk, FlightPattern.AreaScout}) {
            assertEquals(action, MapApproach.start(20, 10, action, true).destination());
        }
    }

    @Test
    void scoutApproachesExactClickBeforeReachingTheHorizontalRadius() {
        var route = MapApproach.start(-17, 511, FlightPattern.AreaScout, false);
        markers.approach(route);
        assertEquals(-17, markers.target().x());
        assertEquals(511, markers.target().z());
        assertFalse(route.reached(-35, 535.1, 30));
        assertTrue(route.reached(-35, 535, 30));
        assertTrue(route.reached(-17, 511, 5));
    }

    @Test
    void manualHighlightMovesAcrossChunksAndClearsTheOldRegion() {
        markers.manual(-1, 512);
        var first = markers.target();
        assertTrue(first.inChunk(-1, 32));
        assertFalse(first.inChunk(0, 32));
        assertNotEquals(0, first.regionHash(-1, 1));
        markers.manual(-17, 512);
        assertNotEquals(first.regionHash(-1, 1), markers.target().regionHash(-1, 1));
        markers.manual(0, 512);
        assertEquals(0, markers.target().regionHash(-1, 1));
        assertNotEquals(0, markers.target().regionHash(0, 1));
        markers.clear();
        assertNull(markers.target());
    }

    @Test
    void projectsDrunkHeadingFromPlayerCoordinatesUsingMinecraftYaw() {
        markers.drunk(-0.5, 12.5, 0);
        assertEquals(-1, markers.target().x());
        assertEquals(140, markers.target().z());
        markers.drunk(-0.5, 12.5, 90);
        assertEquals(-129, markers.target().x());
        assertEquals(12, markers.target().z());
    }

    @Test
    void replacesTargetsUsingBlocksForManualAndGridButChunkCentersForScout() {
        markers.manual(-17, 3);
        markers.sync(false);
        assertEquals(-17, markers.target().x());
        markers.grid(-16.1, 8.9);
        assertEquals(-17, markers.target().x());
        assertEquals(8, markers.target().z());
        markers.scout(new AreaScout.Target(-2, 3));
        assertEquals(-24, markers.target().x());
        assertEquals(56, markers.target().z());
        markers.scout(null);
        assertNull(markers.target());
    }
}
