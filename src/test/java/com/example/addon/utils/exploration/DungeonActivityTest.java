package com.example.addon.utils.exploration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

import com.example.addon.utils.exploration.DungeonActivity.Cell;
import com.example.addon.utils.exploration.DungeonActivity.Access;
import com.example.addon.utils.exploration.DungeonActivity.Sensitivity;
import com.example.addon.utils.exploration.DungeonProximity.Mode;
import com.example.addon.utils.exploration.DungeonProximity.Search;
import com.example.addon.utils.exploration.DungeonActivity.Kind;
import com.example.addon.utils.exploration.DungeonActivity.Point;
import com.example.addon.utils.exploration.DungeonActivity.Room;
import com.example.addon.utils.exploration.DungeonActivity.Span;

import static org.junit.jupiter.api.Assertions.*;

class DungeonActivityTest {
    private static final Search BOTH = new Search(Mode.Both, 12, 16);
    private final Map<Point, Cell> blocks = new HashMap<>();

    private Cell at(int x, int y, int z) {
        Cell edit = blocks.get(new Point(x, y, z));
        if (edit != null) return edit;
        if (x < 0 || x > 8 || z < 0 || z > 6 || y < 0 || y > 4) return Cell.SOLID;
        if (y == 0) return (x + z) % 4 == 0 ? Cell.COBBLE : Cell.MOSSY;
        if (x == 0 || x == 8 || z == 0 || z == 6) return Cell.COBBLE;
        if (x == 4 && y == 1 && z == 3) return Cell.SPAWNER;
        return Cell.AIR;
    }

    private Room inspect() {
        return DungeonActivity.inspect(this::at, 0, 0, 0);
    }

    @Test
    void scansAllRoomSizesAcrossSectionAndChunkBordersWithoutDuplicateBeams() {
        for (int w : new int[]{6, 8}) for (int d : new int[]{6, 8}) {
            DungeonActivity.Grid grid = (x, y, z) -> {
                int i = x + 1, j = z - 15;
                if (i < 0 || i > w || j < 0 || j > d || y < -1 || y > 3) return Cell.SOLID;
                if (y == -1) return Cell.MOSSY;
                if (i == 1 && j == 1 && y == 0) return Cell.CHEST;
                return i == 0 || i == w || j == 0 || j == d ? Cell.COBBLE : Cell.AIR;
            };
            var rooms = new ArrayList<Room>();
            for (int left : new int[]{-16, 0}) for (int back : new int[]{0, 16}) {
                for (int bottom : new int[]{-16, 0}) {
                    DungeonActivity.scanSection((x, y, z) -> grid.at(left + x, bottom + y, back + z).masonry(),
                        grid, left, bottom, 100, back, rooms);
                }
            }
            assertEquals(1, rooms.size());
            assertEquals(List.of(new Point(0, 0, 16)), rooms.getFirst().chests());
            assertEquals(new Point(w / 2 - 1, 0, d / 2 + 15), rooms.getFirst().center());
            assertEquals(60, rooms.getFirst().score());
        }
    }

    @Test
    void doorwayAtTheCornerDoesNotHideAQualifyingChestOrCreateDuplicateRooms() {
        Point chest = new Point(7, 1, 4);
        blocks.put(chest, Cell.CHEST);
        blocks.put(new Point(4, 1, 3), Cell.AIR);
        for (int y = 1; y <= 2; y++) {
            blocks.put(new Point(0, y, 0), Cell.AIR);
            blocks.put(new Point(1, y, 0), Cell.AIR);
            blocks.put(new Point(8, y, 6), Cell.AIR);
        }
        var rooms = new ArrayList<Room>();
        DungeonActivity.scanSection((x, y, z) -> at(x, y, z).masonry(), this::at, 0, 0, 100, 0, rooms);
        assertEquals(1, rooms.size());
        assertEquals(List.of(chest), rooms.getFirst().loot(50, k -> true, p -> true, p -> false).chests());
        assertNull(rooms.getFirst().loot(61, k -> true, p -> true, p -> false));
    }

    @Test
    void intactCornersAloneCannotSubstituteForAMissingWall() {
        for (int x = 1; x < 8; x++) blocks.put(new Point(x, 1, 6), Cell.AIR);
        assertNull(inspect());
    }

    @Test
    void countsOnlyKnownDepthAndAllowsOneSideOpening() {
        for (int y = 5; y < 11; y++) {
            for (int x = 1; x <= 2; x++) for (int z = 1; z <= 2; z++)
                blocks.put(new Point(x, y, z), Cell.AIR);
        }
        assertEquals(35, inspect().score());
        blocks.put(new Point(2, 10, 2), Cell.UNKNOWN);
        assertEquals(15, inspect().score());
        assertEquals(0, inspect().refresh(this::at, Sensitivity.Strict.settings).score());
        blocks.put(new Point(2, 10, 2), Cell.AIR);
        blocks.put(new Point(3, 6, 2), Cell.AIR);
        assertEquals(35, inspect().score());
        blocks.put(new Point(3, 7, 2), Cell.AIR);
        assertEquals(0, inspect().score());
    }

    @Test
    void onlyInteriorChestsInRoomsMeetingTheEnabledScoreQualify() {
        blocks.put(new Point(4, 1, 3), Cell.AIR);
        blocks.put(new Point(0, 1, 3), Cell.CHEST);
        blocks.put(new Point(9, 1, 3), Cell.CHEST);
        blocks.put(new Point(2, 0, 2), Cell.CHEST);
        blocks.put(new Point(2, 5, 2), Cell.CHEST);
        assertNull(inspect().loot(50, k -> true, p -> true, p -> true));

        Point chest = new Point(7, 1, 5);
        blocks.put(chest, Cell.CHEST);
        Room room = inspect();
        assertNull(room.loot(61, k -> true, p -> true, p -> true));
        assertNull(room.loot(25, k -> k != Kind.BROKEN, p -> true, p -> true));
        assertEquals(List.of(chest), room.loot(60, k -> true, p -> true, p -> false).chests());
        blocks.remove(new Point(4, 1, 3));
        assertNull(inspect().loot(1, k -> true, p -> true, p -> false));
    }

    @Test
    void trackerRechecksEvidenceAndCountsPairedChestsOnceBetweenChunkScans() {
        Point first = new Point(1, 1, 2), second = new Point(1, 1, 3), torch = new Point(4, 2, 3);
        blocks.put(first, Cell.CHEST);
        blocks.put(second, Cell.CHEST);
        blocks.put(torch, Cell.TORCH);
        var tracker = new DungeonActivityScan<Integer>();
        Object world = new Object();
        var scans = new ArrayList<Integer>();
        Runnable tick = () -> tracker.tick(world, Set.of(1), c -> true, c -> {
            scans.add(c);
            return List.of(inspect());
        }, this::at, p -> true, p -> false, p -> first, 0, 0, 0, 50, k -> true, Sensitivity.Balanced.settings, BOTH, false);
        tick.run();
        assertTrue(tracker.summary(world, true, false).startsWith("1 chest | "));
        blocks.remove(torch);
        tick.run();
        assertTrue(tracker.rooms(world).isEmpty());
        assertNull(tracker.summary(world, true, false));
        assertEquals("Below 50 pts", tracker.summary(world, false, false));
        blocks.put(torch, Cell.TORCH);
        tick.run();
        assertEquals(1, tracker.rooms(world).size());
        blocks.put(new Point(3, 0, 2), Cell.UNKNOWN);
        tick.run();
        assertTrue(tracker.rooms(world).isEmpty());
        assertEquals(List.of(1), scans);
    }

    @Test
    void newlyDiscoveredChunkIsScannedBeforeExistingRefreshBacklog() {
        var tracker = new DungeonActivityScan<Integer>();
        Object world = new Object();
        var scanned = new LinkedHashSet<>(List.of(1, 2, 3, 4, 5, 6, 7, 8));
        var order = new ArrayList<Integer>();
        Runnable tick = () -> tracker.tick(world, scanned, c -> true, c -> {
            order.add(c);
            return List.of();
        }, this::at, p -> true, p -> false, Function.identity(), 0, 0, 0, 50, k -> true, Sensitivity.Balanced.settings, BOTH, false);
        tick.run();
        assertEquals(List.of(1, 2, 3, 4), order);
        scanned.add(9);
        tracker.discover(world, 9);
        tick.run();
        assertEquals(9, order.get(4));
        assertTrue(order.contains(5));
    }

    @Test
    void spawnerWaitsOnlyForUncheckedEligibleChestsInItsOwnRoom() {
        Point first = new Point(1, 1, 2), second = new Point(7, 1, 5);
        blocks.put(first, Cell.CHEST);
        blocks.put(second, Cell.CHEST);
        blocks.put(new Point(4, 2, 3), Cell.TORCH);
        Room room = inspect().loot(50, k -> true, p -> true, p -> false);
        assertTrue(DungeonActivity.awaitingLoot(List.of(room), room.center(), second::equals));
        assertFalse(DungeonActivity.awaitingLoot(List.of(room), new Point(15, 1, 3), p -> true));
        assertFalse(DungeonActivity.awaitingLoot(List.of(room), room.center(), p -> false));
    }

    @Test
    void removingTheLastChestHidesTheCachedRoom() {
        Point first = new Point(1, 1, 2), second = new Point(6, 2, 4);
        blocks.put(new Point(4, 2, 3), Cell.TORCH);
        blocks.put(first, Cell.CHEST);
        blocks.put(second, Cell.CHEST);
        Room cached = inspect();
        assertEquals(2, cached.loot(50, k -> true, p -> true, p -> true).chests().size());
        assertEquals(List.of(second), cached.loot(50, k -> true, second::equals, p -> false).chests());
        assertNull(cached.loot(50, k -> true, p -> false, p -> true));
    }

    @Test
    void activeSpawnerCanQualifyACachedRoomWithoutStaticEvidence() {
        blocks.put(new Point(2, 1, 2), Cell.CHEST);
        var rooms = new ArrayList<Room>();
        DungeonActivity.scanSection((x, y, z) -> at(x, y, z).masonry(), this::at, 0, 0, 100, 0, rooms);
        Room room = rooms.getFirst();
        assertNull(room.loot(50, k -> true, p -> true, p -> true));
        assertNull(room.loot(25, k -> k != Kind.ACTIVE, p -> true, p -> true));
        Room active = room.loot(25, k -> true, p -> true, room.center()::equals);
        assertEquals(List.of(new DungeonActivity.Evidence(Kind.ACTIVE, room.center())), active.evidence());
        assertEquals(25, active.loot(25, k -> true, p -> true, p -> true).score());
        assertNull(active.loot(25, k -> true, p -> true, p -> false));
    }

    @Test
    void mobsAndTunnelTogetherReachDefaultThreshold() {
        blocks.put(new Point(2, 1, 2), Cell.CHEST);
        for (int z = 0; z > -6; z--) {
            blocks.put(new Point(3, 1, z), Cell.AIR);
            blocks.put(new Point(3, 2, z), Cell.AIR);
        }
        Room room = inspect();
        assertNull(room.loot(50, k -> true, p -> true, p -> false));
        assertEquals(50, room.loot(50, k -> true, p -> true, p -> true).score());
    }

    @Test
    void recognizesAnIntactChestlessRoomButNotAnIsolatedSpawner() {
        assertTrue(DungeonActivity.recognizedSpawner(this::at, 4, 1, 3));
        assertFalse(DungeonActivity.recognizedSpawner((x, y, z) ->
            x == 4 && y == 1 && z == 3 ? Cell.SPAWNER : Cell.SOLID, 4, 1, 3));
        blocks.put(new Point(6, 1, 2), Cell.TORCH);
        assertEquals(50, inspect().score());
        blocks.put(new Point(4, 2, 3), Cell.TORCH);
        assertEquals(50, inspect().score());
    }

    @Test
    void roomLightUtilityAndEnderChestScoreOnceWithoutBecomingLoot() {
        Point light = new Point(0, 3, 2), utility = new Point(2, 1, 2), ender = new Point(6, 1, 4);
        blocks.put(light, Cell.TORCH);
        blocks.put(new Point(5, 1, 2), Cell.TORCH);
        blocks.put(utility, Cell.PLAYER_BLOCK);
        blocks.put(new Point(3, 1, 2), Cell.PLAYER_BLOCK);
        blocks.put(ender, Cell.ENDER_CHEST);
        blocks.put(new Point(7, 1, 4), Cell.ENDER_CHEST);
        Room room = inspect();
        assertEquals(125, room.score());
        assertNull(room.loot(1, k -> true, p -> true, p -> false));
        Point chest = new Point(1, 1, 2);
        blocks.put(chest, Cell.CHEST);
        room = inspect().loot(50, k -> true, p -> true, p -> false);
        assertEquals(List.of(chest), room.chests());
        assertEquals(125, room.score());
        assertEquals(75, room.enabled(k -> k != Kind.ROOM_LIGHT).score());
        blocks.put(light, Cell.LOCAL_EDIT);
        blocks.remove(new Point(5, 1, 2));
        blocks.put(utility, Cell.LOCAL_EDIT);
        blocks.remove(new Point(3, 1, 2));
        blocks.put(ender, Cell.LOCAL_EDIT);
        blocks.remove(new Point(7, 1, 4));
        assertEquals(0, inspect().score());
    }

    @Test
    void roomLightStillCountsAfterSpawnerRemovalButNaturalBlocksDoNot() {
        blocks.put(new Point(4, 1, 3), Cell.AIR);
        blocks.put(new Point(0, 3, 2), Cell.TORCH);
        blocks.put(new Point(6, 1, 2), Cell.OTHER);
        assertEquals(110, inspect().score());
        blocks.remove(new Point(0, 3, 2));
        assertEquals(60, inspect().score());
    }

    @Test
    void ignoresLocalChangesWithoutDiscardingOtherEvidence() {
        blocks.put(new Point(4, 1, 3), Cell.LOCAL_EDIT);
        blocks.put(new Point(4, 2, 3), Cell.LOCAL_EDIT);
        for (int y = 5; y < 11; y++) blocks.put(new Point(2, y, 2), Cell.AIR);
        assertEquals(35, inspect().score());
        blocks.put(new Point(2, 7, 2), Cell.LOCAL_EDIT);
        assertEquals(0, inspect().score());
        blocks.remove(new Point(4, 1, 3));
        assertEquals(0, inspect().score());
    }

    @Test
    void highestSelectableThresholdCanBeReachedInOneRoom() {
        blocks.put(new Point(4, 1, 3), Cell.AIR);
        blocks.put(new Point(4, 0, 1), Cell.HOPPER);
        for (int x = 1; x <= 3; x++) blocks.put(new Point(x, 1, 1), Cell.WATER);
        for (int i = 0; i < 6; i++) {
            blocks.put(new Point(3, 1, -i), Cell.AIR);
            blocks.put(new Point(3, 2, -i), Cell.AIR);
            blocks.put(new Point(1, 5 + i, 2), Cell.FILL);
            blocks.put(new Point(6, 5 + i, 2), Cell.AIR);
        }
        assertEquals(260, inspect().score());
        blocks.put(new Point(4, 2, 3), Cell.TORCH);
        blocks.put(new Point(2, 1, 4), Cell.CHEST);
        blocks.put(new Point(6, 1, 1), Cell.ENDER_CHEST);
        assertEquals(360, inspect().loot(DungeonActivity.MAX_SCORE, k -> true, p -> true, p -> true).score());
    }

    @Test
    void requiresAnIntactFootprintAndKnownCenterBeforeInferringRemoval() {
        assertEquals(0, inspect().score());
        Point center = new Point(4, 1, 3);
        blocks.put(center, Cell.UNKNOWN);
        assertNull(inspect());
        blocks.put(center, Cell.AIR);
        assertEquals(List.of(new DungeonActivity.Evidence(Kind.BROKEN, center)), inspect().evidence());
        assertNull(DungeonActivity.inspect((x, y, z) -> y == 0 ? Cell.MOSSY : Cell.AIR, 0, 0, 0));
    }

    @Test
    void distinguishesOpenAndBackfilledShaftsFromShortHolesAndCaves() {
        for (int y = 5; y < 11; y++) {
            blocks.put(new Point(1, y, 1), Cell.AIR);
            blocks.put(new Point(3, y, 2), Cell.FILL);
        }
        Room room = inspect();
        assertEquals(70, room.score());
        assertEquals(35, room.enabled(k -> k == Kind.DUG).score());
        assertEquals(35, room.enabled(k -> k == Kind.FILLED).score());
        blocks.put(new Point(0, 7, 1), Cell.AIR);
        blocks.put(new Point(2, 7, 1), Cell.AIR);
        blocks.remove(new Point(3, 10, 2));
        assertEquals(15, inspect().score());
        assertEquals(0, inspect().refresh(this::at, Sensitivity.Strict.settings).score());
    }

    @Test
    void cappedAndMixedShaftsShareFilledScoreAndPreferTheDeepestTier() {
        for (int i = 0; i < 3; i++) blocks.put(new Point(1, 5 + i, 1), Cell.AIR);
        blocks.put(new Point(1, 7, 1), Cell.COBBLE);
        assertEquals(15, inspect().enabled(k -> k == Kind.FILLED).score());
        for (int i = 0; i < 6; i++) blocks.put(new Point(5, 5 + i, 3), i % 2 == 0 ? Cell.FILL : Cell.AIR);
        assertEquals(List.of(new DungeonActivity.Evidence(Kind.FILLED, new Point(5, 5, 3), 35,
            List.of(new Span(5, 5, 3, 5, 10, 3)))), inspect().evidence());
        assertEquals(0, inspect().refresh(this::at, new Access(7, 4, 6, true, true)).score());
    }

    @Test
    void followsOpenShaftPastSixBlocksToFindAConcealedCap() {
        for (int i = 5; i < 14; i++) {
            blocks.put(new Point(2, i, 2), Cell.AIR);
            blocks.put(new Point(3, i, 2), Cell.COBBLE);
        }
        assertEquals(35, inspect().enabled(k -> k == Kind.DUG).score());
        blocks.put(new Point(2, 14, 2), Cell.FILL);
        assertEquals(35, inspect().enabled(k -> k == Kind.FILLED).score());
    }

    @Test
    void floorBreachRespectsMinimumDepthAndDoesNotStackWithRoofShaft() {
        for (int i = 0; i < 2; i++) blocks.put(new Point(2, -i, 2), Cell.AIR);
        assertEquals(0, inspect().score());
        blocks.put(new Point(2, -2, 2), Cell.AIR);
        assertEquals(15, inspect().score());
        assertEquals(0, inspect().refresh(this::at, new Access(4, 4, 6, true, true)).score());
        for (int i = 0; i < 6; i++) blocks.put(new Point(6, 5 + i, 4), Cell.AIR);
        assertEquals(35, inspect().score());
        blocks.put(new Point(2, -1, 2), Cell.FILL);
        blocks.put(new Point(1, 1, 4), Cell.CHEST);
        assertEquals(50, inspect().loot(50, k -> true, p -> true, p -> false).score());
        assertNull(inspect().loot(50, k -> k != Kind.FILLED, p -> true, p -> false));
    }

    @Test
    void threeByThreeRequiresSolidCornersAndRejectsWiderCaves() {
        for (int y = 5; y <= 10; y++) for (int x = 2; x <= 4; x++) for (int z = 2; z <= 4; z++)
            blocks.put(new Point(x, y, z), Cell.AIR);
        assertEquals(35, inspect().score());
        blocks.put(new Point(1, 7, 1), Cell.AIR);
        assertEquals(35, inspect().score());
        blocks.put(new Point(1, 7, 5), Cell.AIR);
        assertEquals(0, inspect().score());
        blocks.remove(new Point(1, 7, 1));
        blocks.remove(new Point(1, 7, 5));
        for (int y = 5; y <= 10; y++) for (int z = 2; z <= 4; z++)
            blocks.put(new Point(5, y, z), Cell.AIR);
        assertEquals(0, inspect().score());
    }

    @Test
    void minimumDepthSurvivesACaveExitButDoesNotCountTheCave() {
        for (int y = 5; y <= 10; y++) blocks.put(new Point(3, y, 2), Cell.AIR);
        blocks.put(new Point(2, 8, 2), Cell.AIR);
        blocks.put(new Point(4, 8, 2), Cell.AIR);
        assertEquals(15, inspect().score());
        assertEquals(0, inspect().refresh(this::at, new Access(4, 4, 6, true, true)).score());
    }

    @Test
    void tunnelersKeepsWholeComponentAcrossRadiusAndConnectsThroughOpenDoor() {
        Map<Point, DungeonTunnelers.Type> hits = new HashMap<>();
        for (int x = 20; x <= 30; x++) {
            Point p = new Point(x, 1, 3);
            blocks.put(p, Cell.AIR);
            hits.put(p, DungeonTunnelers.Type.CRAWL);
        }
        var source = new DungeonTunnelers.Detections(hits, 4, 8, 2);
        Room room = DungeonTunnelers.apply(inspect(), this::at, source, BOTH);
        assertEquals(13, room.score());
        assertEquals(11, room.routes().getFirst().path().size());

        hits.clear();
        for (int x = 8; x <= 20; x++) for (int y = 1; y <= 2; y++) {
            Point p = new Point(x, y, 3);
            blocks.put(p, Cell.AIR);
            if (x > 8) hits.put(p, DungeonTunnelers.Type.TUNNEL);
        }
        for (int y = 3; y <= 4; y++) blocks.put(new Point(8, y, 3), Cell.AIR);
        room = DungeonTunnelers.apply(inspect(), this::at, source, new Search(Mode.Connected, 0, 0));
        assertEquals(25, room.score());
        assertFalse(room.routes().getFirst().nearby());
        blocks.put(new Point(8, 1, 3), Cell.SOLID);
        blocks.put(new Point(8, 2, 3), Cell.SOLID);
        blocks.put(new Point(8, 3, 3), Cell.SOLID);
        blocks.put(new Point(8, 4, 3), Cell.SOLID);
        assertEquals(0, DungeonTunnelers.apply(inspect(), this::at, source, new Search(Mode.Connected, 0, 0)).score());
    }

    @Test
    void tunnelersRejectsPreviouslyDetectedPassageWhenBothEndsAreSealed() {
        Map<Point, DungeonTunnelers.Type> hits = new HashMap<>();
        for (int y = 1; y <= 2; y++) {
            Point p = new Point(12, y, 3);
            blocks.put(p, Cell.AIR);
            blocks.put(new Point(13, y, 3), Cell.AIR);
            hits.put(p, DungeonTunnelers.Type.TUNNEL);
        }
        var source = new DungeonTunnelers.Detections(hits, 4, 8, 2);
        assertEquals(13, DungeonTunnelers.apply(inspect(), this::at, source, BOTH).score());
        for (int y = 1; y <= 2; y++) blocks.remove(new Point(13, y, 3));
        assertEquals(0, DungeonTunnelers.apply(inspect(), this::at, source, BOTH).score());
        for (int y = 1; y <= 2; y++) blocks.put(new Point(13, y, 3), Cell.UNKNOWN);
        assertEquals(0, DungeonTunnelers.apply(inspect(), this::at, source, BOTH).score());
    }

    @Test
    void tunnelersSupportsLaddersAndSupplementalWideAndFilledShafts() {
        Map<Point, DungeonTunnelers.Type> hits = new HashMap<>();
        for (int y = 7; y <= 12; y++) {
            Point p = new Point(12, y, 3);
            blocks.put(p, Cell.AIR);
            blocks.put(new Point(13, y, 3), Cell.LADDER);
            hits.put(p, DungeonTunnelers.Type.LADDER);
        }
        var source = new DungeonTunnelers.Detections(hits, 4, 8, 2, 4);
        Room room = DungeonTunnelers.apply(inspect(), this::at, source, BOTH);
        assertEquals(18, room.score());
        blocks.put(new Point(13, 9, 3), Cell.LOCAL_EDIT);
        assertEquals(0, DungeonTunnelers.apply(inspect(), this::at, source, BOTH).score());

        for (int y = 5; y <= 10; y++) {
            blocks.put(new Point(1, y, 2), Cell.AIR);
            blocks.put(new Point(2, y, 2), Cell.AIR);
            blocks.put(new Point(6, y, 4), Cell.FILL);
        }
        Room original = inspect();
        Room combined = DungeonTunnelers.supplement(
            DungeonTunnelers.apply(original, this::at, new DungeonTunnelers.Detections(Map.of(), 4, 8, 2), BOTH), original);
        assertEquals(70, combined.score());
        assertEquals(2, combined.routes().size());
    }

    @Test
    void filledShaftSupersedesOverlappingTunnelersHole() {
        Map<Point, DungeonTunnelers.Type> hits = new HashMap<>();
        for (int y = 5; y <= 10; y++) {
            Point p = new Point(4, y, 2);
            blocks.put(p, Cell.AIR);
            hits.put(p, DungeonTunnelers.Type.HOLE);
        }
        blocks.put(new Point(4, 11, 2), Cell.FILL);
        Room original = inspect();
        Room combined = DungeonTunnelers.supplement(
            DungeonTunnelers.apply(original, this::at, new DungeonTunnelers.Detections(hits, 4, 8, 2), BOTH), original);
        assertEquals(35, combined.score());
        assertEquals(Kind.FILLED, combined.routes().getFirst().kind());
        assertEquals(1, combined.routes().size());
    }

    @Test
    void splitShaftTracesBothDirectionsAndDeduplicatesTheExactCaveSpan() {
        blocks.put(new Point(1, 1, 2), Cell.CHEST);
        for (int y = 5; y <= 33; y++) blocks.put(new Point(4, y, 2), Cell.AIR);
        for (int y = 11; y <= 26; y++) {
            blocks.put(new Point(3, y, 2), Cell.AIR);
            blocks.put(new Point(5, y, 2), Cell.AIR);
        }
        Room room = inspect();
        var lower = room.routes().getFirst();
        Span upperSpan = new Span(4, 27, 2, 4, 33, 2);
        var upper = new DungeonActivity.Evidence(Kind.DUG, new Point(4, 27, 2), 35, List.of(upperSpan));
        var splits = new DungeonSplitShafts();
        splits.trace(lower, this::at, 15, 3, false);
        assertTrue(splits.gaps.isEmpty());
        splits.trace(lower, this::at, 16, 3, false);
        assertEquals(Set.of(lower.shaft(), upperSpan), splits.sections);
        assertEquals(Set.of(new Span(4, 11, 2, 4, 26, 2)), splits.gaps);
        splits.clear();
        splits.trace(upper, this::at, 16, 3, false);
        assertEquals(Set.of(lower.shaft(), upperSpan), splits.sections);
        splits.trace(lower, this::at, 16, 3, false);
        assertEquals(1, splits.gaps.size());
        assertEquals(35, room.score());
        assertEquals(1, room.routes().size());
    }

    @Test
    void splitShaftFollowsMultipleCavesWithoutOutliningTheOpenSpace() {
        for (int y = 5; y <= 21; y++) blocks.put(new Point(4, y, 2), Cell.AIR);
        for (int y : List.of(10, 15)) {
            blocks.put(new Point(3, y, 2), Cell.AIR);
            blocks.put(new Point(5, y, 2), Cell.AIR);
        }
        var splits = new DungeonSplitShafts();
        splits.trace(inspect().routes().getFirst(), this::at, 1, 3, false);
        assertEquals(Set.of(new Span(4, 5, 2, 4, 9, 2), new Span(4, 11, 2, 4, 14, 2),
            new Span(4, 16, 2, 4, 21, 2)), splits.sections);
        assertEquals(Set.of(new Span(4, 10, 2, 4, 10, 2), new Span(4, 15, 2, 4, 15, 2)), splits.gaps);
    }

    @Test
    void splitShaftRequiresOpenLoadedGapAndEnoughEnclosedBlocksOnTheSameColumn() {
        for (int y = 5; y <= 17; y++) blocks.put(new Point(4, y, 2), Cell.AIR);
        for (int y = 11; y <= 14; y++) {
            blocks.put(new Point(3, y, 2), Cell.AIR);
            blocks.put(new Point(5, y, 2), Cell.AIR);
        }
        var lower = inspect().routes().getFirst();
        var splits = new DungeonSplitShafts();
        splits.trace(lower, this::at, 16, 4, true);
        assertTrue(splits.sections.isEmpty());
        Point gap = new Point(4, 12, 2);
        for (Cell blocker : List.of(Cell.SOLID, Cell.UNKNOWN, Cell.LOCAL_EDIT, Cell.FILL, Cell.WATER)) {
            blocks.put(gap, blocker);
            splits.trace(lower, this::at, 16, 3, false);
            assertTrue(splits.gaps.isEmpty(), blocker.name());
        }
        splits.trace(lower, this::at, 16, 3, true);
        assertEquals(1, splits.gaps.size());
        splits.clear();
        blocks.put(gap, Cell.AIR);
        for (int y = 15; y <= 20; y++) {
            blocks.put(new Point(4, y, 2), Cell.SOLID);
            blocks.put(new Point(5, y, 2), Cell.AIR);
        }
        splits.trace(lower, this::at, 16, 3, true);
        assertTrue(splits.gaps.isEmpty());
    }

    @Test
    void tunnelersCanValidateRoutesAboveDungeonDiscoveryYLimit() {
        blocks.put(new Point(1, 1, 2), Cell.CHEST);
        Map<Point, DungeonTunnelers.Type> hits = new HashMap<>();
        for (int y = 5; y <= 12; y++) {
            Point p = new Point(4, y, 2);
            blocks.put(p, Cell.AIR);
            hits.put(p, DungeonTunnelers.Type.HOLE);
        }
        var tracker = new DungeonActivityScan<Integer>();
        Object world = new Object();
        DungeonActivity.Grid capped = (x, y, z) -> y > 5 ? Cell.UNKNOWN : at(x, y, z);
        tracker.tick(world, Set.of(1), c -> true, c -> List.of(inspect()), capped, p -> true,
            p -> false, Function.identity(), 0, 0, 0, 50, k -> true, Sensitivity.Balanced.settings,
            BOTH, true, new DungeonTunnelers.Detections(hits, 4, 8, 2), this::at);
        assertEquals(35, tracker.previews(world).getFirst().points());
        assertEquals(5, tracker.previews(world).getFirst().point().y());
    }

    @Test
    void tunnelersPreviewsMissingShaftWithoutChangingScoreOrDuplicatingItWhenScanArrives() {
        Point chest = new Point(1, 1, 2);
        blocks.put(chest, Cell.CHEST);
        Map<Point, DungeonTunnelers.Type> hits = new HashMap<>();
        for (int y = 5; y <= 12; y++) {
            Point p = new Point(4, y, 2);
            blocks.put(p, Cell.AIR);
            hits.put(p, DungeonTunnelers.Type.HOLE);
        }
        var empty = new DungeonTunnelers.Detections(Map.of(), 4, 8, 2);
        var detections = new DungeonTunnelers.Detections(hits, 4, 8, 2);
        var tracker = new DungeonActivityScan<Integer>();
        Object world = new Object();
        java.util.function.Consumer<DungeonTunnelers.Detections> tick = source ->
            tracker.tick(world, Set.of(1), c -> true, c -> List.of(inspect()), this::at, p -> true,
                p -> false, Function.identity(), 0, 0, 0, 50, k -> true,
                Sensitivity.Balanced.settings, BOTH, true, source);
        tick.accept(empty);
        assertEquals(1, tracker.previews(world).size());
        assertEquals(Kind.DUG, tracker.previews(world).getFirst().kind());
        assertTrue(tracker.rooms(world).isEmpty());
        assertTrue(tracker.summary(world, true, true).contains("0/50 pts"));
        tick.accept(detections);
        assertEquals(1, tracker.previews(world).size());
        assertEquals(35, tracker.previews(world).getFirst().points());
        assertTrue(tracker.rooms(world).isEmpty());
        assertTrue(tracker.summary(world, true, true).contains("dug shaft +35"));
        blocks.put(new Point(3, 8, 2), Cell.LOCAL_EDIT);
        tick.accept(detections);
        assertEquals(8, tracker.previews(world).getFirst().points());
        assertTrue(tracker.summary(world, true, true).contains("8/50 pts"));
        blocks.remove(chest);
        tick.accept(detections);
        assertTrue(tracker.previews(world).isEmpty());
        blocks.put(chest, Cell.CHEST);
        blocks.remove(new Point(3, 8, 2));
        tick.accept(null);
        assertEquals(35, tracker.previews(world).getFirst().points());
    }

    @Test
    void missingTunnelRemainsVisualOnlyEvenWhenAnotherClueQualifiesTheRoom() {
        blocks.put(new Point(2, 1, 2), Cell.CHEST);
        for (int z = 0; z > -6; z--) {
            blocks.put(new Point(3, 1, z), Cell.AIR);
            blocks.put(new Point(3, 2, z), Cell.AIR);
        }
        var tracker = new DungeonActivityScan<Integer>();
        Object world = new Object();
        var empty = new DungeonTunnelers.Detections(Map.of(), 4, 8, 2);
        java.util.function.Consumer<Boolean> tick = tunnels ->
            tracker.tick(world, Set.of(1), c -> true, c -> List.of(inspect()), this::at, p -> true,
                p -> true, Function.identity(), 0, 0, 0, 50, k -> tunnels || k != Kind.TUNNEL,
                Sensitivity.Balanced.settings, new Search(Mode.Connected, 0, 0), true, empty);
        tick.accept(true);
        assertTrue(tracker.rooms(world).isEmpty());
        assertEquals(Kind.TUNNEL, tracker.previews(world).getFirst().kind());
        blocks.put(new Point(6, 1, 2), Cell.TORCH);
        tick.accept(true);
        assertEquals(75, tracker.rooms(world).getFirst().score());
        assertEquals(1, tracker.previews(world).size());
        tick.accept(false);
        assertTrue(tracker.previews(world).isEmpty());
    }

    @Test
    void tunnelersNearbyHoleAndWideTunnelUseExistingRouteScoring() {
        blocks.put(new Point(1, 1, 2), Cell.CHEST);
        Map<Point, DungeonTunnelers.Type> hits = new HashMap<>();
        for (int y = 7; y <= 12; y++) {
            Point p = new Point(12, y, 3);
            blocks.put(p, Cell.AIR);
            hits.put(p, DungeonTunnelers.Type.HOLE);
        }
        for (int x = -6; x <= -3; x++) for (int z = 2; z <= 3; z++) for (int y = 1; y <= 2; y++) {
            Point p = new Point(x, y, z);
            blocks.put(p, Cell.AIR);
            hits.put(p, DungeonTunnelers.Type.TUNNEL);
        }
        var result = DungeonTunnelers.apply(inspect(), this::at, new DungeonTunnelers.Detections(hits, 4, 8, 2), BOTH);
        assertEquals(31, result.score());
        assertEquals(2, result.routes().size());
        assertTrue(result.routes().stream().allMatch(e -> e.nearby()));
        assertEquals(0, DungeonTunnelers.apply(inspect(), this::at, new DungeonTunnelers.Detections(hits, 4, 8, 2),
            new Search(Mode.Connected, 12, 16)).score());
    }

    @Test
    void tunnelersMeasuresFullHoleWhenOnlyItsEndIsInsideVerticalRange() {
        Map<Point, DungeonTunnelers.Type> hits = new HashMap<>();
        for (int y = 20; y <= 30; y++) {
            Point p = new Point(12, y, 3);
            blocks.put(p, Cell.AIR);
            hits.put(p, DungeonTunnelers.Type.HOLE);
        }
        var source = new DungeonTunnelers.Detections(hits, 4, 8, 2);
        Room room = DungeonTunnelers.apply(inspect(), this::at, source, BOTH);
        assertEquals(18, room.score());
        assertEquals(new Span(12, 20, 3, 12, 30, 3), room.routes().getFirst().shaft());
        assertEquals(0, DungeonTunnelers.apply(inspect(), this::at, source, new Search(Mode.Both, 12, 15)).score());
        for (int y = 20; y <= 30; y++) blocks.put(new Point(11, y, 3), Cell.UNKNOWN);
        assertEquals(0, DungeonTunnelers.apply(inspect(), this::at, source, BOTH).score());
    }

    @Test
    void deepShaftThroughWallTopReachesChestRoomWithoutSidePassage() {
        blocks.put(new Point(1, 1, 2), Cell.CHEST);
        for (int y = 3; y <= 120; y++) blocks.put(new Point(8, y, 3), Cell.AIR);
        Room room = proximity(BOTH);
        assertEquals(35, room.score());
        assertEquals(1, room.routes().size());
        assertEquals(new Span(8, 5, 3, 8, 36, 3), room.routes().getFirst().shaft());
        assertEquals(0, proximity(new Search(Mode.Proximity, 12, 16)).score());
        var tracker = new DungeonActivityScan<Integer>();
        Object world = new Object();
        tracker.tick(world, Set.of(1), c -> true, c -> List.of(inspect()), this::at, p -> true,
            p -> false, Function.identity(), 0, 119, 0, 20, k -> k != Kind.DUG, Sensitivity.Balanced.settings, BOTH, true);
        assertTrue(tracker.summary(world, true, true).contains("dug shaft disabled"));
        assertTrue(tracker.rooms(world).isEmpty());
        blocks.put(new Point(8, 4, 3), Cell.COBBLE);
        assertEquals(0, inspect().score());
        assertEquals(18, proximity(BOTH).score());
    }

    @Test
    void shaftStraddlingInteriorAndWallIsOneRoute() {
        for (int x = 7; x <= 8; x++) for (int y = 4; y <= 24; y++)
            blocks.put(new Point(x, y, 2), Cell.AIR);
        Room room = inspect();
        assertEquals(35, room.score());
        assertEquals(1, room.routes().size());
        assertEquals(new Span(7, 5, 2, 8, 24, 2), room.routes().getFirst().shaft());
    }

    @Test
    void sideShaftRequiresAnUnbrokenPassageWithinRadiusEvenAtUpperWall() {
        for (int y = 3; y <= 10; y++) blocks.put(new Point(4, y, -3), Cell.AIR);
        assertEquals(0, inspect().score());
        for (int z = 0; z > -3; z--) {
            blocks.put(new Point(4, 3, z), Cell.AIR);
            blocks.put(new Point(4, 4, z), Cell.AIR);
        }
        assertEquals(35, inspect().refresh(this::at, new Access(3, 3, 4, true, true)).score());
        assertEquals(0, inspect().refresh(this::at, new Access(3, 2, 4, true, true)).score());
        assertEquals(0, inspect().refresh(this::at, new Access(3, 0, 4, true, true)).score());
        blocks.put(new Point(4, 4, -1), Cell.UNKNOWN);
        assertEquals(0, inspect().score());
    }

    @Test
    void pathsFollowVerifiedTerrainPastTheScoringMinimum() {
        for (int y = 5; y <= 14; y++) for (int x = 1; x <= 2; x++)
            blocks.put(new Point(x, y, 3), Cell.FILL);
        for (int z = 0; z >= -9; z--) for (int y = 1; y <= 2; y++)
            blocks.put(new Point(4, y, z), Cell.AIR);
        blocks.put(new Point(4, 1, -8), Cell.UNKNOWN);
        var room = inspect();
        assertEquals(60, room.score());
        assertEquals(new Span(1, 5, 3, 2, 14, 3), room.evidence().getFirst().shaft());
        var tunnel = room.evidence().getLast();
        assertNull(tunnel.shaft());
        assertEquals(List.of(new Span(4, 1, -7, 4, 2, 0)), tunnel.path());
    }

    @Test
    void connectedSidePassageCanLeadDownToAPartiallyFilledShaft() {
        for (int x = 8; x <= 10; x++) {
            blocks.put(new Point(x, 1, 3), Cell.AIR);
            blocks.put(new Point(x, 2, 3), Cell.AIR);
        }
        for (int y = 0; y > -6; y--) blocks.put(new Point(10, y, 3), Cell.AIR);
        blocks.put(new Point(10, -2, 3), Cell.FILL);
        assertEquals(35, inspect().enabled(k -> k == Kind.FILLED).score());
        assertEquals(List.of(new Span(10, -5, 3, 10, 0, 3), new Span(8, 1, 3, 10, 2, 3)),
            inspect().evidence().getFirst().path());
        blocks.put(new Point(9, 1, 3), Cell.LOCAL_EDIT);
        assertEquals(0, inspect().score());
    }

    @Test
    void debugShowsShortShaftWithoutPublishingBelowThresholdTargets() {
        Point chest = new Point(1, 1, 2);
        blocks.put(chest, Cell.CHEST);
        for (int y = 5; y <= 7; y++) blocks.put(new Point(3, y, 2), Cell.AIR);
        var tracker = new DungeonActivityScan<Integer>();
        Object world = new Object();
        Runnable tick = () -> tracker.tick(world, Set.of(1), c -> true, c -> List.of(inspect()),
            this::at, p -> true, p -> false, Function.identity(), 0, 0, 0, 50, k -> true, Sensitivity.Balanced.settings, BOTH, true);
        tick.run();
        assertTrue(tracker.rooms(world).isEmpty());
        assertEquals(1, tracker.previews(world).size());
        assertTrue(tracker.previews(new Object()).isEmpty());
        assertNull(tracker.summary(world, true, false));
        assertTrue(tracker.summary(world, true, true).contains("15/50 pts | dug shaft +15"));
        blocks.remove(chest);
        tick.run();
        assertTrue(tracker.previews(world).isEmpty());
        assertEquals("Debug: Searching", tracker.summary(world, true, true));
    }

    @Test
    void enclosedStaircasesInEitherDirectionUseTunnelEvidence() {
        for (int slope : new int[]{-1, 1}) {
            blocks.clear();
            for (int i = 0; i < 6; i++) for (int h = 1; h <= 3; h++)
                blocks.put(new Point(3, h + i * slope, -i), Cell.AIR);
            assertEquals(25, inspect().enabled(k -> k == Kind.TUNNEL).score());
            var steps = inspect().enabled(k -> k == Kind.TUNNEL).evidence().getFirst().path();
            assertEquals(6, steps.size());
            for (int i = 0; i < 6; i++)
                assertEquals(new Span(3, 1 + slope * i, -i, 3, 3 + slope * i, -i), steps.get(i));
            blocks.put(new Point(3, 3 + 4 * slope, -4), Cell.UNKNOWN);
            assertEquals(25, inspect().score());
            assertEquals(0, inspect().refresh(this::at, Sensitivity.Strict.settings).score());
        }
    }

    @Test
    void countsEachClueOnceAndRequiresAContinuousTwoHighTunnel() {
        blocks.put(new Point(4, 2, 3), Cell.TORCH);
        blocks.put(new Point(5, 1, 3), Cell.TORCH);
        for (int z = 0; z > -6; z--) {
            blocks.put(new Point(3, 1, z), Cell.AIR);
            blocks.put(new Point(3, 2, z), Cell.AIR);
        }
        assertEquals(75, inspect().score());
        blocks.put(new Point(3, 2, -5), Cell.UNKNOWN);
        assertEquals(75, inspect().score());
        assertEquals(50, inspect().refresh(this::at, Sensitivity.Strict.settings).score());
    }

    @Test
    void presetsControlCrawlLengthAndReportNearMisses() {
        for (int i = 0; i < 3; i++) blocks.put(new Point(3, 1, -i), Cell.AIR);
        Room room = inspect();
        assertEquals(0, room.score());
        assertTrue(room.diagnostics().contains("Tunnel too short 3/4"));
        assertEquals(25, room.refresh(this::at, Sensitivity.Sensitive.settings).score());
        blocks.put(new Point(3, 1, -3), Cell.AIR);
        assertEquals(25, inspect().score());
        assertEquals(0, room.refresh(this::at, Sensitivity.Strict.settings).score());
    }

    @Test
    void wideAndPartiallyFilledTunnelsDoNotDuplicateRoutes() {
        for (int width : new int[]{2, 3}) {
            blocks.clear();
            for (int x = 2; x < 2 + width; x++) for (int y = 1; y <= width; y++)
                for (int z = 0; z > -6; z--) blocks.put(new Point(x, y, z), z == -2 ? Cell.FILL : Cell.AIR);
            Room room = inspect();
            assertEquals(25, room.score());
            assertEquals(1, room.routes().size());
            assertEquals(List.of(new Span(2, 1, -5, 1 + width, width, 0)), room.routes().getFirst().path());
        }
    }

    @Test
    void tracesTwoBendsWithoutCrossingSolidRock() {
        for (int y = 1; y <= 2; y++) {
            for (int z = 0; z >= -2; z--) blocks.put(new Point(2, y, z), Cell.AIR);
            for (int x = 3; x <= 5; x++) blocks.put(new Point(x, y, -2), Cell.AIR);
            for (int z = -3; z >= -5; z--) blocks.put(new Point(5, y, z), Cell.AIR);
        }
        assertEquals(List.of(new Span(2, 1, -2, 2, 2, 0), new Span(3, 1, -2, 5, 2, -2),
            new Span(5, 1, -5, 5, 2, -3)), inspect().routes().getFirst().path());
        blocks.put(new Point(3, 1, -2), Cell.LOCAL_EDIT);
        assertEquals(0, inspect().score());
    }

    @Test
    void waterStaggerAndRepeatedRoutesRespectScoringAndDetectorToggles() {
        for (int y = 5; y <= 10; y++) blocks.put(new Point(1, y, 1), Cell.WATER);
        for (int y = 5; y <= 7; y++) blocks.put(new Point(4, y, 3), Cell.AIR);
        for (int y = 7; y <= 10; y++) blocks.put(new Point(5, y, 3), Cell.AIR);
        Room room = inspect();
        assertEquals(35, room.score());
        assertEquals(2, room.routes().size());
        assertEquals(2, room.routes().getLast().path().size());
        assertEquals(new Span(5, 7, 3, 5, 10, 3), room.routes().getLast().shaft());
        assertTrue(room.enabled(k -> k != Kind.DUG).routes().isEmpty());
        assertTrue(room.refresh(this::at, Sensitivity.Strict.settings).routes().isEmpty());
    }

    @Test
    void interruptedShaftAndWallGapAreOptionalButUnknownBlocksNeverBridge() {
        for (int y = 5; y <= 10; y++) blocks.put(new Point(2, y, 3), Cell.AIR);
        blocks.put(new Point(2, 7, 3), Cell.SOLID);
        assertEquals(35, inspect().enabled(k -> k == Kind.FILLED).score());
        assertEquals(0, inspect().refresh(this::at, Sensitivity.Strict.settings).score());
        blocks.put(new Point(2, 7, 3), Cell.UNKNOWN);
        assertEquals(0, inspect().score());
        assertTrue(inspect().diagnostics().contains("Shaft too shallow 2/3"));
        for (int i = 0; i < 6; i++) blocks.put(new Point(3, 1, -i), Cell.AIR);
        blocks.put(new Point(4, 1, -1), Cell.AIR);
        assertEquals(25, inspect().score());
        assertEquals(0, inspect().refresh(this::at, Sensitivity.Strict.settings).score());
    }

    @Test
    void staggerCannotUseAnOpenCaveAsItsElbow() {
        blocks.put(new Point(2, 5, 2), Cell.AIR);
        for (int i = 1; i <= 4; i++) for (int j = 1; j <= 4; j++)
            blocks.put(new Point(i, 6, j), Cell.AIR);
        for (int y = 7; y < 12; y++) blocks.put(new Point(3, y, 2), Cell.AIR);
        assertEquals(0, inspect().score());
    }

    @Test
    void tunnelsAndShaftsKeepAllEntrancesButOnlyOneScoreAndSegmentPerKind() {
        for (int x : new int[]{2, 6}) {
            for (int y = 5; y < 11; y++) blocks.put(new Point(x, y, 2), Cell.AIR);
            for (int z = 0; z > -5; z--) blocks.put(new Point(x, 1, z), Cell.AIR);
        }
        blocks.put(new Point(1, 1, 3), Cell.CHEST);
        Room result = inspect().loot(50, k -> true, p -> true, p -> false);
        assertEquals(60, result.score());
        assertEquals(4, result.routes().size());
        assertEquals(2, result.evidence().size());
    }

    @Test
    void disconnectedShaftPreviewsWithoutLootAndTracksLiveChanges() {
        Point chest = new Point(1, 1, 2);
        blocks.put(chest, Cell.CHEST);
        for (int y = 7; y <= 12; y++) blocks.put(new Point(4, y, 3), Cell.AIR);
        var tracker = new DungeonActivityScan<Integer>();
        Object world = new Object();
        Runnable tick = () -> tracker.tick(world, Set.of(1), c -> true, c -> List.of(inspect()),
            this::at, p -> true, p -> false, Function.identity(), 0, 0, 0, 50, k -> true, Sensitivity.Balanced.settings, BOTH, true);
        for (int i = 0; i < 16; i++) tick.run();
        assertTrue(tracker.rooms(world).isEmpty());
        assertEquals(1, tracker.nearbyPreviews(world).size());
        assertTrue(tracker.summary(world, true, true).contains("nearby dug shaft +18"));
        blocks.put(new Point(4, 10, 3), Cell.UNKNOWN);
        tick.run();
        assertEquals(8, tracker.nearbyPreviews(world).getFirst().points());
        blocks.put(new Point(4, 6, 3), Cell.LOCAL_EDIT);
        tick.run();
        assertTrue(tracker.nearbyPreviews(world).isEmpty());
        blocks.remove(new Point(4, 6, 3));
        for (int i = 0; i < 16; i++) tick.run();
        assertEquals(1, tracker.nearbyPreviews(world).size());
        blocks.remove(chest);
        tick.run();
        assertTrue(tracker.nearbyPreviews(world).isEmpty());
        assertTrue(tracker.rooms(world).isEmpty());
    }

    private Room proximity(Search search) {
        DungeonProximity scanner = new DungeonProximity();
        Room room = inspect();
        Room result = room;
        for (int i = 0; i < 20; i++) result = scanner.update(room, this::at, Sensitivity.Balanced.settings, search);
        return result;
    }

    @Test
    void bothPrefersConnectedEvidenceAndProximityExcludesConnectedRoutes() {
        blocks.put(new Point(1, 1, 2), Cell.CHEST);
        for (int y = 5; y <= 7; y++) blocks.put(new Point(2, y, 2), Cell.AIR);
        for (int y = 7; y <= 12; y++) blocks.put(new Point(6, y, 3), Cell.AIR);
        Room combined = proximity(BOTH);
        assertEquals(2, combined.routes().size());
        assertEquals(15, combined.score());
        assertEquals(1, proximity(new Search(Mode.Connected, 12, 16)).routes().size());
        Room nearby = proximity(new Search(Mode.Proximity, 12, 16));
        assertEquals(18, nearby.score());
        assertEquals(1, nearby.routes().size());
        assertTrue(nearby.enabled(k -> k != Kind.DUG).routes().isEmpty());
    }

    @Test
    void proximityFindsThroughRoutesWithoutSolidEndsInRange() {
        blocks.put(new Point(1, 1, 2), Cell.CHEST);
        for (int x = -24; x <= 30; x++) for (int y = 1; y <= 2; y++)
            blocks.put(new Point(x, y, -4), Cell.AIR);
        for (int y = -25; y <= 30; y++) blocks.put(new Point(12, y, 3), Cell.AIR);
        Room room = proximity(BOTH);
        assertEquals(2, room.routes().size());
        assertEquals(31, room.score());
        assertNull(room.loot(50, k -> true, p -> true, p -> false));
    }

    @Test
    void openSearchBoundaryDoesNotTurnAWideCaveIntoRoutes() {
        blocks.put(new Point(1, 1, 2), Cell.CHEST);
        for (int x = -16; x <= 24; x++) for (int z = -10; z <= -3; z++)
            for (int y = -2; y <= 5; y++) blocks.put(new Point(x, y, z), Cell.AIR);
        assertTrue(proximity(BOTH).routes().isEmpty());
    }

    @Test
    void proximityFindsShaftCrossingFloorAndTunnelBetweenCaves() {
        blocks.put(new Point(1, 1, 2), Cell.CHEST);
        for (int y = -3; y <= 3; y++) blocks.put(new Point(12, y, 3), Cell.AIR);
        for (int z = -5; z <= 10; z++) {
            int radius = z < 0 || z > 5 ? 3 : 0;
            for (int x = -6 - radius; x <= -6 + radius; x++)
                for (int y = 1; y <= 2; y++) blocks.put(new Point(x, y, z), Cell.AIR);
        }
        Room room = proximity(BOTH);
        assertEquals(2, room.routes().size());
        assertEquals(31, room.score());
    }

    @Test
    void elevatedWallTunnelCountsAsConnectedEvenWithoutSideShaftSearch() {
        blocks.put(new Point(1, 1, 2), Cell.CHEST);
        for (int x = 8; x <= 13; x++) for (int y = 3; y <= 4; y++)
            blocks.put(new Point(x, y, 3), Cell.AIR);
        assertEquals(25, DungeonActivity.inspect(this::at, 0, 0, 0, new Access(3, 0, 4, true, true)).score());
        assertEquals(0, proximity(new Search(Mode.Proximity, 12, 16)).score());
    }

    @Test
    void proximityLimitsAreMeasuredFromRoomEdgesAndDoNotCountATunnelTwice() {
        blocks.put(new Point(1, 1, 2), Cell.CHEST);
        for (int z = 1; z <= 5; z++) for (int y = 1; y <= 2; y++) blocks.put(new Point(20, y, z), Cell.AIR);
        for (int y = 20; y < 26; y++) blocks.put(new Point(3, y, 3), Cell.FILL);
        Room room = proximity(BOTH);
        assertEquals(2, room.routes().size());
        assertEquals(13, room.enabled(k -> k == Kind.TUNNEL).score());
        assertEquals(18, room.enabled(k -> k == Kind.FILLED).score());
        assertEquals(0, proximity(new Search(Mode.Both, 11, 15)).score());
        assertNull(room.loot(50, k -> true, p -> true, p -> false));
        assertEquals(56, room.loot(50, k -> true, p -> true, p -> true).score());
    }

    @Test
    void requiresCollectionInfrastructureAndWaterForFarmEvidence() {
        for (int x = 1; x <= 3; x++) blocks.put(new Point(x, 1, 1), Cell.WATER);
        assertEquals(0, inspect().score());
        blocks.put(new Point(4, 0, 1), Cell.HOPPER);
        blocks.put(new Point(4, 2, 3), Cell.TORCH);
        Room room = inspect();
        assertEquals(155, room.score());
        assertEquals(Kind.FARM, room.evidence().getFirst().kind());
        assertEquals(75, room.enabled(k -> k != Kind.FARM).score());
    }
}
