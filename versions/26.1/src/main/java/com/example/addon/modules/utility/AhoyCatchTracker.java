package com.example.addon.modules.utility;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

final class AhoyCatchTracker {
    private static final long SPAWN_WINDOW = 60;
    private static final long PICKUP_WINDOW = 300;
    private static final double MAX_SPAWN_DISTANCE_SQUARED = 1.0;

    private static final class Reel {
        final double x;
        final double y;
        final double z;
        final double playerX;
        final double playerY;
        final double playerZ;
        final long tick;
        int candidate = -1;
        boolean ambiguous;

        Reel(double x, double y, double z, double playerX, double playerY, double playerZ, long tick, boolean ambiguous) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.playerX = playerX;
            this.playerY = playerY;
            this.playerZ = playerZ;
            this.tick = tick;
            this.ambiguous = ambiguous;
        }
    }

    private final List<Reel> reels = new ArrayList<>();

    void clear() {
        reels.clear();
    }

    void reel(double x, double y, double z, double playerX, double playerY, double playerZ, long tick, boolean nearbyItems) {
        expire(tick);
        reels.add(new Reel(x, y, z, playerX, playerY, playerZ, tick, nearbyItems));
    }

    boolean spawn(int id, double x, double y, double z, double vx, double vy, double vz, long tick) {
        expire(tick);
        List<Reel> matches = new ArrayList<>();
        for (Reel reel : reels) {
            double dx = reel.x - x;
            double dy = reel.y - y;
            double dz = reel.z - z;
            if (tick >= reel.tick && tick - reel.tick <= SPAWN_WINDOW
                && dx * dx + dy * dy + dz * dz <= MAX_SPAWN_DISTANCE_SQUARED) {
                matches.add(reel);
            }
        }
        if (matches.size() != 1) {
            for (Reel reel : matches) reel.ambiguous = true;
            return !matches.isEmpty();
        }
        Reel reel = matches.get(0);
        double dx = reel.playerX - x;
        double dy = reel.playerY - y;
        double dz = reel.playerZ - z;
        double lift = Math.sqrt(Math.sqrt(dx * dx + dy * dy + dz * dz)) * 0.08;
        if (!Double.isFinite(vx) || !Double.isFinite(vy) || !Double.isFinite(vz)
            || Math.abs(vx - dx * 0.1) > 0.1 || Math.abs(vy - (dy * 0.1 + lift)) > 0.1
            || Math.abs(vz - dz * 0.1) > 0.1 || reel.candidate != -1) reel.ambiguous = true;
        else reel.candidate = id;
        return reel.ambiguous;
    }

    boolean pickup(int id, long tick) {
        expire(tick);
        Iterator<Reel> iterator = reels.iterator();
        while (iterator.hasNext()) {
            Reel reel = iterator.next();
            if (reel.candidate != id) continue;
            iterator.remove();
            return !reel.ambiguous;
        }
        return false;
    }

    boolean tracks(int id) {
        return reels.stream().anyMatch(reel -> reel.candidate == id && !reel.ambiguous);
    }

    private void expire(long tick) {
        reels.removeIf(reel -> tick < reel.tick || tick - reel.tick > PICKUP_WINDOW);
    }
}
