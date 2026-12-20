package com.example.addon.utils;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Thread-safe registry of entity IDs that should render with a glow outline.
 *
 * The most recent active module wins; removing it restores the previous color.
 */
public final class GlowingRegistry {
    private GlowingRegistry() {}

    private static final Map<Integer, LinkedHashMap<Class<?>, Integer>> COLORS = new HashMap<>();

    /** Default opaque white — used when a caller registers an ID without a color. */
    private static final int DEFAULT_COLOR = 0xFFFFFFFF;

    // ── Registration ──────────────────────────────────────────────────────────

    /** Register an entity with a specific packed ARGB (or RGB) color. */
    public static synchronized void add(Class<?> owner, int entityId, int argbColor) {
        // Ensure alpha is non-zero if a 24-bit RGB value (0xRRGGBB) was passed
        if ((argbColor & 0xFF000000) == 0) {
            argbColor |= 0xFF000000;
        }
        COLORS.computeIfAbsent(entityId, ignored -> new LinkedHashMap<>()).putLast(owner, argbColor);
    }

    public static synchronized void remove(Class<?> owner, int entityId) {
        var colors = COLORS.get(entityId);
        if (colors == null) return;
        colors.remove(owner);
        if (colors.isEmpty()) COLORS.remove(entityId);
    }

    public static synchronized void clear(Class<?> owner) {
        COLORS.values().removeIf(colors -> colors.remove(owner) != null && colors.isEmpty());
    }

    // ── Queries ───────────────────────────────────────────────────────────────

    public static synchronized boolean isGlowing(int entityId) {
        return COLORS.containsKey(entityId);
    }

    public static synchronized boolean isEmpty() {
        return COLORS.isEmpty();
    }

    /**
     * Returns the packed ARGB color (0xAARRGGBB) for this entity, or DEFAULT_COLOR
     * if not registered. Always call isGlowing() first if you only want to act on
     * registered entities.
     */
    public static synchronized int getColor(int entityId) {
        var colors = COLORS.get(entityId);
        return colors == null ? DEFAULT_COLOR : colors.sequencedValues().getLast();
    }

    /**
     * Returns the 24-bit RGB color (0xRRGGBB) for mixins targeting
     * Entity#getTeamColorValue().
     */
    public static int getRgbColor(int entityId) {
        return getColor(entityId) & 0x00FFFFFF;
    }
}