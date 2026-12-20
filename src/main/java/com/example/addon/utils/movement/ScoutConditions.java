package com.example.addon.utils.movement;

import java.util.Arrays;

public final class ScoutConditions {
    @FunctionalInterface
    public interface Loaded {
        boolean at(int x, int z);
    }

    private final int[] reach = new int[4];
    private int radius;
    private int lagSince = -1;
    private boolean delayed;

    public int radius() { return radius; }
    public boolean delayed() { return delayed; }

    public void measure(Loaded loaded, int x, int z, int limit) {
        limit = Math.clamp(limit, 1, 32);
        for (int i = 0; i < 4; i++) {
            int dx = i == 0 ? 1 : i == 1 ? -1 : 0;
            int dz = i == 2 ? 1 : i == 3 ? -1 : 0;
            int distance = 0;
            while (distance < limit && loaded.at(x + dx * (distance + 1), z + dz * (distance + 1))) distance++;
            reach[i] = distance;
        }
        // One missing strip shouldn't collapse the spacing of the next pass.
        Arrays.sort(reach);
        radius = Math.max(1, reach[1]);
    }

    public void checkProgress(Loaded loaded, int x, int z, float yaw, boolean mapped, int tick) {
        double angle = Math.toRadians(yaw);
        int ahead = Math.min(3, radius);
        boolean ready = mapped && loaded.at(x, z);
        for (int i = 1; ready && i <= ahead; i++) {
            ready = loaded.at(x - (int) Math.round(Math.sin(angle) * i), z + (int) Math.round(Math.cos(angle) * i));
        }
        if (ready) lagSince = -1;
        else if (lagSince < 0) lagSince = tick;
        delayed = lagSince >= 0 && tick - lagSince >= 40;
    }
}
