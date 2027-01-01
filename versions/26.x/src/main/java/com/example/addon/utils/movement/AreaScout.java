package com.example.addon.utils.movement;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** All coordinates are Minecraft chunks, except player and waypoint positions. */
public final class AreaScout {
    public static final int SIDE = 50;
    public static final int TOTAL = SIDE * SIDE;

    public record Target(int x, int z) {
        public int blockX() { return x * 16 + 8; }
        public int blockZ() { return z * 16 + 8; }
    }

    public record Area(int originX, int originZ) {
        // Include chunk centres in the half-open square around the captured block.
        public int minX() { return Math.floorDiv(originX + 7, 16) - SIDE / 2; }
        public int minZ() { return Math.floorDiv(originZ + 7, 16) - SIDE / 2; }
        public int maxX() { return minX() + SIDE - 1; }
        public int maxZ() { return minZ() + SIDE - 1; }

        public boolean contains(int x, int z) {
            return x >= minX() && x <= maxX() && z >= minZ() && z <= maxZ();
        }
    }

    @FunctionalInterface
    public interface Coverage {
        /** Returns null while saved terrain is unavailable, never an empty substitute. */
        BitSet read(int regionX, int regionZ, boolean requestLoad);
    }

    private static final class Region {
        final int x, z, left, right, top, bottom, size;
        BitSet mapped;
        int count;
        double distance;

        Region(Area area, int x, int z) {
            this.x = x;
            this.z = z;
            left = Math.max(x * 32, area.minX());
            right = Math.min(x * 32 + 31, area.maxX());
            top = Math.max(z * 32, area.minZ());
            bottom = Math.min(z * 32 + 31, area.maxZ());
            size = (right - left + 1) * (bottom - top + 1);
        }

        void measure(double px, double pz) {
            double dx = Math.clamp(px, left, right) - px;
            double dz = Math.clamp(pz, top, bottom) - pz;
            distance = dx * dx + dz * dz;
        }

        boolean contains(Target target) {
            return target != null && target.x >> 5 == x && target.z >> 5 == z;
        }
    }

    private final List<Region> regions = new ArrayList<>();
    private final Region[][] byPosition;
    private final Area area;
    private final Map<Target, Integer> skipped = new HashMap<>();
    private int mapped, indexed, cursor;
    private Target target;
    private int lastProgress;
    private double closest;
    private boolean playerMapped;

    public AreaScout(Area area) {
        this.area = area;
        byPosition = new Region[(area.maxX() >> 5) - (area.minX() >> 5) + 1]
                               [(area.maxZ() >> 5) - (area.minZ() >> 5) + 1];
        for (int x = area.minX() >> 5; x <= area.maxX() >> 5; x++) {
            for (int z = area.minZ() >> 5; z <= area.maxZ() >> 5; z++) {
                Region region = new Region(area, x, z);
                regions.add(region);
                byPosition[x - (area.minX() >> 5)][z - (area.minZ() >> 5)] = region;
            }
        }
    }

    public int mapped() { return mapped; }
    public boolean indexed() { return indexed == TOTAL; }
    public boolean complete() { return goalReached(100); }
    public boolean goalReached(int percent) { return mapped * 100 >= TOTAL * percent; }
    public Target target() { return target; }
    public boolean playerMapped() { return playerMapped; }

    private boolean refresh(Region r, Coverage coverage, boolean request) {
        BitSet bits = coverage.read(r.x, r.z, request);
        if (bits == null) return false;
        if (r.mapped == null) indexed += r.size;
        mapped -= r.count;
        r.mapped = bits;
        r.count = 0;
        if (r.size == 1024) r.count = bits.cardinality();
        else if (!bits.isEmpty()) {
            for (int x = r.left; x <= r.right; x++)
                for (int z = r.top; z <= r.bottom; z++)
                    if (bits.get(index(x, z))) r.count++;
        }
        mapped += r.count;
        return true;
    }

    private static int index(int x, int z) {
        return (z & 31) * 32 + (x & 31);
    }

    public void skip(int tick) {
        if (target != null) skipped.put(target, tick + 1200);
        target = null;
    }

    public void update(Coverage coverage, double blockX, double blockZ, float yaw, int tick) {
        update(coverage, blockX, blockZ, yaw, tick, 0);
    }

    public void update(Coverage coverage, double blockX, double blockZ, float yaw, int tick, int radius) {
        // Amortize the initial index. Only request disk loads for nearby candidates.
        for (int i = 0; i < 32 && cursor < regions.size(); i++) {
            int position = cursor++;
            Region r = byPosition[position / byPosition[0].length][position % byPosition[0].length];
            if (r.mapped == null) refresh(r, coverage, false);
        }
        if (cursor == regions.size() && !indexed()) cursor = 0;
        double px = (blockX - 8) / 16, pz = (blockZ - 8) / 16;
        int cx = (int) Math.floor(blockX / 16), cz = (int) Math.floor(blockZ / 16);
        playerMapped = !area.contains(cx, cz);
        skipped.values().removeIf(until -> tick >= until);
        for (Region r : regions) {
            r.measure(px, pz);
            if (r.distance <= Math.max(64, radius * radius) || r.contains(target)) {
                boolean ready = refresh(r, coverage, false);
                if (r.x == cx >> 5 && r.z == cz >> 5 && area.contains(cx, cz))
                    playerMapped = ready && r.mapped.get(index(cx, cz));
                if (r.contains(target) && (!ready || r.mapped.get(index(target.x, target.z)))) target = null;
            }
        }
        if (target != null) {
            double distance = Math.hypot(target.x - px, target.z - pz);
            if (distance < closest - 0.5) {
                closest = distance;
                lastProgress = tick;
            }
            if (tick - lastProgress < 300 && (closest > 1 || distance < 2)) return;
            skip(tick);
        }
        if (complete()) return;

        regions.sort(Comparator.comparingDouble(r -> r.distance));
        double best = Double.POSITIVE_INFINITY;
        double headingX = -Math.sin(Math.toRadians(yaw)), headingZ = Math.cos(Math.toRadians(yaw));
        for (Region r : regions) {
            if (r.distance > best) break;
            if (r.count == r.size) continue;
            if (!refresh(r, coverage, true)) {
                // Never jump past a closer, still-loading region to a distant gap.
                break;
            }
            if (r.count == r.size) continue;
            for (int z = r.top; z <= r.bottom; z++) {
                for (int x = r.left; x <= r.right; x++) {
                    if (r.mapped.get(index(x, z))) continue;
                    double dx = x - px, dz = z - pz;
                    double d2 = dx * dx + dz * dz;
                    if (d2 >= best) continue;
                    double distance = Math.sqrt(d2);
                    double turn = distance - dx * headingX - dz * headingZ;
                    double score = d2 + Math.max(4, radius) * turn;
                    if (radius > 0) score += frontierPenalty(x, z, distance, radius);
                    if (score >= best) continue;
                    Target candidate = new Target(x, z);
                    if (skipped.containsKey(candidate)) continue;
                    best = score;
                    target = candidate;
                    closest = distance;
                    lastProgress = tick;
                }

            }
        }
    }

    private double frontierPenalty(int x, int z, double distance, int radius) {
        int known = 0, open = 0;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dz == 0) continue;
                int nx = x + dx, nz = z + dz;
                if (!area.contains(nx, nz)) continue;
                Region neighbor = byPosition[(nx >> 5) - (area.minX() >> 5)][(nz >> 5) - (area.minZ() >> 5)];
                if (neighbor.mapped == null) continue;
                if (neighbor.mapped.get(index(nx, nz))) known++;
                else open++;
            }
        }
        // Together with distance squared this favors a lead of 4/3 of the loaded radius.
        double offset = distance - 2 * radius;
        double penalty = 2 * offset * offset;
        if (known == 0) penalty += 3 * radius * radius;
        if (open < 2) penalty += 5 * radius * radius;
        return penalty;
    }
}
