package com.example.addon.utils.movement;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

public record ScoutQueue(List<AreaScout.Area> areas, int index) {
    public static final int MAX_QUEUED = 2;
    private static final int MAX_SAVED_AREAS = 6;
    private static final long WORLD_LIMIT = 30_000_000L;

    public enum Direction { North, South, East, West }

    public ScoutQueue {
        areas = List.copyOf(areas);
        if (areas.isEmpty() || areas.size() > MAX_SAVED_AREAS || index < 0 || index >= areas.size()
            || areas.size() - index - 1 > MAX_QUEUED)
            throw new IllegalArgumentException("Invalid scout queue.");
    }

    public static ScoutQueue create(AreaScout.Area origin, int count, Direction direction) {
        if (count < 0 || count > MAX_QUEUED || direction == null)
            throw new IllegalArgumentException("Invalid scout queue settings.");
        List<AreaScout.Area> areas = new ArrayList<>();
        areas.add(origin);
        int dx = direction == Direction.East ? 1 : direction == Direction.West ? -1 : 0;
        int dz = direction == Direction.South ? 1 : direction == Direction.North ? -1 : 0;
        for (int i = 1; i <= count; i++) {
            long x = origin.originX() + (long) dx * i * AreaScout.SIDE * 16;
            long z = origin.originZ() + (long) dz * i * AreaScout.SIDE * 16;
            if (Math.abs(x) > WORLD_LIMIT || Math.abs(z) > WORLD_LIMIT)
                throw new IllegalArgumentException("Queued area would extend beyond the world boundary.");
            AreaScout.Area area = new AreaScout.Area((int) x, (int) z);
            if ((long) area.minX() * 16 < -WORLD_LIMIT || ((long) area.maxX() + 1) * 16 > WORLD_LIMIT
                || (long) area.minZ() * 16 < -WORLD_LIMIT || ((long) area.maxZ() + 1) * 16 > WORLD_LIMIT)
                throw new IllegalArgumentException("Queued area would extend beyond the world boundary.");
            areas.add(area);
        }
        return new ScoutQueue(areas, 0);
    }

    public AreaScout.Area current() { return areas.get(index); }
    public int remaining() { return areas.size() - index - 1; }
    public ScoutQueue advance() { return remaining() == 0 ? null : new ScoutQueue(areas, index + 1); }
    public ScoutQueue clear() { return new ScoutQueue(List.of(current()), 0); }

    public String serialize() {
        StringBuilder text = new StringBuilder("queue5 ").append(index);
        for (AreaScout.Area area : areas) text.append('\n').append(area.originX()).append(' ').append(area.originZ());
        return text.toString();
    }

    public void save(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), "scout-", ".tmp");
        try {
            Files.writeString(temporary, serialize());
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public static ScoutQueue load(Path file) throws IOException {
        if (Files.notExists(file)) throw new IOException("Use Create Area first.");
        return parse(Files.readString(file));
    }

    public static ScoutQueue parse(String text) throws IOException {
        String[] fields = text.strip().split("\\s+");
        try {
            if (fields.length == 2 && !fields[0].startsWith("queue"))
                return new ScoutQueue(List.of(area(fields[0], fields[1])), 0);
            if (fields.length < 4 || fields.length % 2 != 0 || fields.length > 2 + 2 * MAX_SAVED_AREAS)
                throw new IllegalArgumentException("Invalid scout queue format.");
            int index = Integer.parseInt(fields[1]);
            List<AreaScout.Area> areas = new ArrayList<>();
            for (int i = 2; i < fields.length; i += 2) areas.add(area(fields[i], fields[i + 1]));
            if (index >= 0 && index < areas.size() && areas.size() - index - 1 > MAX_QUEUED)
                throw new IOException("Saved scout queue has more than two remaining areas. It was not changed; use Create Area to replace it.");
            ScoutQueue queue = new ScoutQueue(areas, index);
            return switch (fields[0]) {
                case "queue1", "queue3" -> migrate(queue, 800);
                case "queue2", "queue4" -> migrate(queue, 8000);
                case "queue5" -> queue;
                default -> throw new IllegalArgumentException("Invalid scout queue format.");
            };
        } catch (IllegalArgumentException ex) {
            throw new IOException("Invalid saved scout area or queue. Recreate the area.", ex);
        }
    }

    private static ScoutQueue migrate(ScoutQueue old, int spacing) {
        if (old.remaining() == 0) return old;
        AreaScout.Area first = old.current(), second = old.areas.get(old.index + 1);
        long dx = (long) second.originX() - first.originX(), dz = (long) second.originZ() - first.originZ();
        Direction direction;
        if (dx == spacing && dz == 0) direction = Direction.East;
        else if (dx == -spacing && dz == 0) direction = Direction.West;
        else if (dx == 0 && dz == spacing) direction = Direction.South;
        else if (dx == 0 && dz == -spacing) direction = Direction.North;
        else throw new IllegalArgumentException("Invalid previous scout queue spacing.");
        for (int i = old.index + 1; i < old.areas.size(); i++) {
            AreaScout.Area area = old.areas.get(i);
            if ((long) area.originX() != first.originX() + (i - old.index) * dx
                || (long) area.originZ() != first.originZ() + (i - old.index) * dz)
                throw new IllegalArgumentException("Invalid previous scout queue spacing.");
        }
        List<AreaScout.Area> migrated = new ArrayList<>(old.areas.subList(0, old.index));
        migrated.addAll(create(old.current(), old.remaining(), direction).areas());
        return new ScoutQueue(migrated, old.index);
    }

    private static AreaScout.Area area(String x, String z) {
        int ax = Integer.parseInt(x), az = Integer.parseInt(z);
        if (Math.abs((long) ax) > WORLD_LIMIT || Math.abs((long) az) > WORLD_LIMIT)
            throw new IllegalArgumentException("Scout area is outside the world.");
        return new AreaScout.Area(ax, az);
    }
}
