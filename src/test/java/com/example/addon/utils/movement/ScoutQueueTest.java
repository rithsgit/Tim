package com.example.addon.utils.movement;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class ScoutQueueTest {
    @Test
    void createsAdjacentAreasInEveryDirection() {
        var first = new AreaScout.Area(-13, 27);
        for (var direction : ScoutQueue.Direction.values()) {
            var queue = ScoutQueue.create(first, 2, direction);
            assertEquals(3, queue.areas().size());
            for (int i = 1; i < queue.areas().size(); i++) {
                var previous = queue.areas().get(i - 1);
                var next = queue.areas().get(i);
                switch (direction) {
                    case North -> assertEquals(previous.minZ() - 1, next.maxZ());
                    case South -> assertEquals(previous.maxZ() + 1, next.minZ());
                    case West -> assertEquals(previous.minX() - 1, next.maxX());
                    case East -> assertEquals(previous.maxX() + 1, next.minX());
                }
            }
        }
    }

    @Test
    void savesProgressAndLoadsLegacyOrigins() throws IOException {
        var queue = ScoutQueue.create(new AreaScout.Area(12, -30), 2, ScoutQueue.Direction.North).advance();
        assertEquals(queue, ScoutQueue.parse(queue.serialize()));
        assertEquals(1, queue.remaining());
        assertEquals(queue.current(), queue.clear().current());
        assertEquals(0, queue.clear().remaining());
        assertNull(queue.advance().advance());
        assertEquals(new AreaScout.Area(12, -30), ScoutQueue.parse("12 -30").current());
    }

    @Test
    void persistsProgressAndReplacesLegacyArea(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("world").resolve("area.txt");
        assertThrows(IOException.class, () -> ScoutQueue.load(file));
        Files.createDirectories(file.getParent());
        Files.writeString(file, "12 -30");
        var queue = ScoutQueue.create(ScoutQueue.load(file).current(), 2, ScoutQueue.Direction.West).advance();
        queue.save(file);
        assertEquals(queue, ScoutQueue.load(file));
        queue.clear().save(file);
        assertEquals(0, ScoutQueue.load(file).remaining());
    }

    @Test
    void migratesOldQueuesAroundTheCurrentAreaWithoutOverlaps() throws IOException {
        for (var direction : ScoutQueue.Direction.values()) {
            int dx = direction == ScoutQueue.Direction.East ? 8000 : direction == ScoutQueue.Direction.West ? -8000 : 0;
            int dz = direction == ScoutQueue.Direction.South ? 8000 : direction == ScoutQueue.Direction.North ? -8000 : 0;
            String saved = "queue4 1\n0 0\n" + dx + " " + dz + "\n" + (2 * dx) + " " + (2 * dz);
            var queue = ScoutQueue.parse(saved);
            assertEquals(new AreaScout.Area(dx, dz), queue.current());
            assertEquals(new AreaScout.Area(dx + dx / 10, dz + dz / 10), queue.areas().get(2));
            assertEquals(queue, ScoutQueue.parse(queue.serialize()));
        }
        assertEquals(new AreaScout.Area(800, 0), ScoutQueue.parse("queue1 0\n0 0\n800 0").areas().get(1));
        assertEquals(new AreaScout.Area(800, 0), ScoutQueue.parse("queue3 0\n0 0\n800 0").areas().get(1));
        assertThrows(IOException.class, () -> ScoutQueue.parse("queue2 0\n0 0\n8000 0\n24000 0"));
        assertThrows(IOException.class, () -> ScoutQueue.parse("queue1 0\n0 0\n800 0\n2400 0"));
    }

    @Test
    void preservesLongSavedQueuesInsteadOfDiscardingRemainingAreas(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("area.txt");
        String old = "queue2 0\n0 0\n8000 0\n16000 0\n24000 0";
        Files.writeString(file, old);
        IOException error = assertThrows(IOException.class, () -> ScoutQueue.load(file));
        assertTrue(error.getMessage().contains("more than two"));
        assertEquals(old, Files.readString(file));

        var progressed = ScoutQueue.parse("queue2 3\n0 0\n8000 0\n16000 0\n24000 0\n32000 0\n40000 0");
        assertEquals(3, progressed.index());
        assertEquals(2, progressed.remaining());
        assertEquals(new AreaScout.Area(24000, 0), progressed.current());
        assertEquals(new AreaScout.Area(24800, 0), progressed.areas().get(4));
        assertEquals(new AreaScout.Area(25600, 0), progressed.areas().get(5));
        assertEquals(progressed, ScoutQueue.parse(progressed.serialize()));
    }

    @Test
    void rejectsInvalidFilesAndWorldBoundaryOverflow() {
        assertThrows(IOException.class, () -> ScoutQueue.parse("queue1 3\n0 0\n800 0"));
        assertThrows(IOException.class, () -> ScoutQueue.parse("queue1 0\n0"));
        assertThrows(IOException.class, () -> ScoutQueue.parse("30000001 0"));
        assertThrows(IllegalArgumentException.class,
            () -> ScoutQueue.create(new AreaScout.Area(29_999_000, 0), 2, ScoutQueue.Direction.East));
        assertThrows(IllegalArgumentException.class,
            () -> ScoutQueue.create(new AreaScout.Area(0, 0), 3, ScoutQueue.Direction.East));
    }

    @Test
    void showsAndInvalidatesQueuedOutlinesWhenQueueChanges() {
        var queue = ScoutQueue.create(new AreaScout.Area(0, 0), 2, ScoutQueue.Direction.East);
        var queued = queue.areas().get(1);
        int x = queued.minX(), z = queued.minZ();
        int activeColor = 0x123456ff;
        assertNotEquals(0, ScoutQueueOverlay.color(queue, null, true, activeColor, true, true, x, z));
        assertEquals(activeColor, ScoutQueueOverlay.color(queue, null, true, activeColor, true, false, x, z));
        assertEquals(0, ScoutQueueOverlay.color(queue, null, true, activeColor, false, true, x, z));
        assertEquals(0, ScoutQueueOverlay.color(queue, null, false, activeColor, true, true, x, z));
        int hash = ScoutQueueOverlay.regionHash(queue, null, true, activeColor, true, true, x >> 5, z >> 5);
        assertNotEquals(0, hash);
        assertNotEquals(hash, ScoutQueueOverlay.regionHash(queue.advance(), null, true, activeColor, true, true, x >> 5, z >> 5));
        var far = queue.areas().get(2);
        assertEquals(0, ScoutQueueOverlay.regionHash(queue.clear(), null, true, activeColor, true, true,
            far.maxX() >> 5, far.maxZ() >> 5));
    }
}
