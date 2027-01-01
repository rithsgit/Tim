package com.example.addon.utils.movement;

import com.example.addon.utils.XaeroMinimapWaypoints;
import java.util.Objects;
import java.util.function.Consumer;
import xaero.map.mods.SupportMods;

public final class FlightMarkers {
    public record Marker(int x, int z, String name, String symbol, String color) {
        public boolean inChunk(int cx, int cz) {
            return x >> 4 == cx && z >> 4 == cz;
        }

        public int regionHash(int rx, int rz) {
            if (x >> 9 != rx || z >> 9 != rz) return 0;
            return 1 + ((x >> 4) & 31) + 32 * ((z >> 4) & 31);
        }
    }

    private final Consumer<String> warning;
    private Marker target;
    private Marker shown;
    private XaeroMinimapWaypoints.Handle handle;
    private int retryTicks;
    private boolean warned;

    public FlightMarkers(Consumer<String> warning) {
        this.warning = warning;
    }

    public void manual(int x, int z) {
        target = new Marker(x, z, "Manual", "+", "WHITE");
    }

    public void approach(MapApproach approach) {
        int x = approach.x(), z = approach.z();
        switch (approach.destination()) {
            case Manual -> manual(x, z);
            case Drunk -> drunkTarget(x, z);
            case Grid, Circle -> grid(x, z);
            case AreaScout -> target = new Marker(x, z, "Scout", "S", "YELLOW");
            default -> throw new IllegalArgumentException("Unsupported map destination: " + approach.destination());
        }
    }

    public void drunk(double x, double z, float yaw) {
        double angle = Math.toRadians(yaw);
        drunkTarget((int) Math.floor(x - 128 * Math.sin(angle)), (int) Math.floor(z + 128 * Math.cos(angle)));
    }

    private void drunkTarget(int x, int z) {
        target = new Marker(x, z, "Drunk", "~", "PURPLE");
    }

    public void grid(double x, double z) {
        target = new Marker((int) Math.floor(x), (int) Math.floor(z), "Grid", "#", "AQUA");
    }

    public void scout(AreaScout.Target point) {
        target = point == null ? null : new Marker(point.blockX(), point.blockZ(), "Scout", "S", "YELLOW");
    }

    public Marker target() { return target; }

    public void clear() {
        target = null;
        retryTicks = 0;
        sync(false);
    }

    public void sync(boolean visible) {
        Marker next = visible ? target : null;
        if (Objects.equals(next, shown)) return;
        if (retryTicks > 0) {
            retryTicks--;
            return;
        }
        Marker previous = shown;
        try {
            if (handle != null) {
                XaeroMinimapWaypoints.removeChecked(handle);
                handle = null;
                shown = null;
            }
            if (next != null) {
                handle = XaeroMinimapWaypoints.addTemporaryChecked(next.x(), 0, next.z(),
                    next.name(), next.symbol(), next.color(), false);
                shown = next;
            }
            warned = false;
        } catch (ReflectiveOperationException | IllegalStateException | IllegalArgumentException ex) {
            if (!warned) warning.accept("Xaero waypoint unavailable.");
            warned = true;
            retryTicks = 200;
        } finally {
            // World Map caches Minimap's waypoints while the map is open.
            if (previous != shown && SupportMods.minimap() && SupportMods.xaeroMinimap != null)
                SupportMods.xaeroMinimap.requestWaypointsRefresh();
        }
    }
}
