package com.example.addon.modules.exploration;

import com.example.addon.modules.exploration.LandmarkAssistant.Kind;
import java.util.ArrayDeque;
import java.util.EnumMap;

public final class LandmarkFindings {
    public record Target(Kind kind, int x, int y, int z, String label, double distanceSq) {}
    public static final class Summary {
        private int count;
        private Target nearest;
        public int count() { return count; }
        public Target nearest() { return nearest; }
    }
    private final EnumMap<Kind, Summary> summaries = new EnumMap<>(Kind.class);
    private final ArrayDeque<Target> seen = new ArrayDeque<>();
    private Target nearest, discovery;
    private boolean discover;
    private double px, py, pz;

    void begin(double x, double y, double z, boolean discover) {
        px = x;
        py = y;
        pz = z;
        this.discover = discover;
        summaries.clear();
        nearest = discovery = null;
    }

    void clear() {
        begin(0, 0, 0, false);
        seen.clear();
    }

    void add(Kind kind, int x, int y, int z, String label, boolean landmark) {
        double dx = x + 0.5 - px, dy = y + 0.5 - py, dz = z + 0.5 - pz;
        double d = dx * dx + dy * dy + dz * dz;
        Summary row = summaries.computeIfAbsent(kind, ignored -> new Summary());
        row.count++;
        if (row.nearest == null || d < row.nearest.distanceSq()) {
            row.nearest = new Target(kind, x, y, z, label, d);
            if (nearest == null || d < nearest.distanceSq()) nearest = row.nearest;
        }
        if (!discover || !landmark || (discovery != null && discovery.distanceSq() <= d)) return;
        for (Target previous : seen) {
            if (previous.kind() != kind) continue;
            double sx = x - previous.x(), sz = z - previous.z();
            if (sx * sx + sz * sz <= 96 * 96) return;
        }
        discovery = new Target(kind, x, y, z, label, d);
    }

    Summary summary(Kind kind) { return summaries.get(kind); }
    Target nearest() { return nearest; }

    Target takeDiscovery() {
        if (discovery != null) {
            if (seen.size() >= 256) seen.removeFirst();
            seen.addLast(discovery);
        }
        Target next = discovery;
        discovery = null;
        return next;
    }
}
