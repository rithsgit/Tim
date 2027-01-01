package com.example.addon.utils.movement;

public final class ScoutQueueOverlay {
    private static final int[] QUEUE_COLORS = {
        0x55dd88cc, 0xffaa44cc, 0xff66aacc, 0xcc88ffcc, 0x55ddffcc
    };

    private ScoutQueueOverlay() {}

    public static int color(ScoutQueue queue, AreaScout.Target target, boolean outline, int activeColor,
                            boolean showQueue, boolean colorQueue, int x, int z) {
        var active = queue.current();
        if (target != null && target.x() == x && target.z() == z) return 0xffffd700;
        if (!outline) return 0;
        if (active.contains(x, z)) {
            if (x == active.originX() >> 4 && z == active.originZ() >> 4) return 0xffb060ff;
            if (edge(active, x, z)) return activeColor;
        }
        if (showQueue) {
            for (int i = queue.index() + 1; i < queue.areas().size(); i++) {
                var area = queue.areas().get(i);
                if (area.contains(x, z) && edge(area, x, z))
                    return colorQueue ? QUEUE_COLORS[(i - 1) % QUEUE_COLORS.length] : activeColor;
            }
        }
        return 0;
    }

    private static boolean edge(AreaScout.Area area, int x, int z) {
        return x == area.minX() || x == area.maxX() || z == area.minZ() || z == area.maxZ();
    }

    public static int regionHash(ScoutQueue queue, AreaScout.Target target, boolean outline, int activeColor,
                                 boolean showQueue, boolean colorQueue, int x, int z) {
        int hash = 0;
        boolean highlighted = false;
        if (target != null && target.x() >> 5 == x && target.z() >> 5 == z) {
            hash = 1 + (target.x() & 31) + 32 * (target.z() & 31);
            highlighted = true;
        }
        if (outline) {
            int last = showQueue ? queue.areas().size() : queue.index() + 1;
            for (int i = queue.index(); i < last; i++) {
                var area = queue.areas().get(i);
                int left = area.minX() >> 5, right = area.maxX() >> 5;
                int top = area.minZ() >> 5, bottom = area.maxZ() >> 5;
                if (x < left || x > right || z < top || z > bottom) continue;
                int color = i == queue.index() || !colorQueue ? activeColor : QUEUE_COLORS[(i - 1) % QUEUE_COLORS.length];
                boolean origin = i == queue.index() && x == area.originX() >> 9 && z == area.originZ() >> 9;
                boolean boundary = color != 0 && (x == left || x == right || z == top || z == bottom);
                if (origin || boundary) {
                    hash = 31 * (31 * hash + area.hashCode()) + color;
                    highlighted = true;
                }
            }
        }
        return highlighted && hash == 0 ? -1 : hash;
    }
}
