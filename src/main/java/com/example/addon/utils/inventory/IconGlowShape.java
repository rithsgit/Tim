package com.example.addon.utils.inventory;

import java.util.ArrayList;
import java.util.List;

public final class IconGlowShape {
    public static final int STRENGTH_LEVELS = 32;

    private IconGlowShape() {}

    public static boolean isFlatQuad(int[] vertices) {
        int stride = vertices.length / 4;
        if (stride < 3 || stride * 4 != vertices.length) return false;
        for (int i = 0; i < 4; i++) {
            float z = Float.intBitsToFloat(vertices[i * stride + 2]);
            if (!Float.isFinite(z) || z < 0.4687F || z > 0.5313F) return false;
        }
        return true;
    }

    public static boolean isFullFace(int[] vertices) {
        int stride = vertices.length / 4;
        if (stride < 3 || stride * 4 != vertices.length) return false;
        int corners = 0;
        for (int i = 0; i < 4; i++) {
            float x = Float.intBitsToFloat(vertices[i * stride]);
            float y = Float.intBitsToFloat(vertices[i * stride + 1]);
            int cx = Math.abs(x) < 0.0001F ? 0 : Math.abs(x - 1) < 0.0001F ? 1 : -1;
            int cy = Math.abs(y) < 0.0001F ? 0 : Math.abs(y - 1) < 0.0001F ? 1 : -1;
            if (cx < 0 || cy < 0) return false;
            corners |= 1 << (cx + 2 * cy);
        }
        return corners == 15;
    }

    public static boolean hasStandardUV(int[] vertices, float minU, float maxU, float minV, float maxV) {
        int stride = vertices.length / 4;
        if (stride < 6 || stride * 4 != vertices.length) return false;
        for (int i = 0; i < 4; i++) {
            int offset = i * stride;
            if (!hasStandardUV(Float.intBitsToFloat(vertices[offset]), Float.intBitsToFloat(vertices[offset + 1]),
                Float.intBitsToFloat(vertices[offset + 4]), Float.intBitsToFloat(vertices[offset + 5]),
                minU, maxU, minV, maxV)) return false;
        }
        return true;
    }

    public static boolean hasStandardUV(float x, float y, float u, float v,
                                        float minU, float maxU, float minV, float maxV) {
        if (!(maxU > minU) || !(maxV > minV)) return false;
        float normalizedU = (u - minU) / (maxU - minU);
        float normalizedV = (v - minV) / (maxV - minV);
        return Float.isFinite(normalizedU) && Float.isFinite(normalizedV)
            && Math.abs(normalizedU - x) < 0.125F && Math.abs(normalizedV - (1 - y)) < 0.125F;
    }

    public static List<Span> create(byte[] mask, int size, float left, float top) {
        boolean[][] opaque = new boolean[18][18];
        for (int y = -1; y <= 16; y++) {
            for (int x = -1; x <= 16; x++) {
                int sx = (int) Math.floor((x + 0.5F - left) * 16 / size);
                int sy = (int) Math.floor((y + 0.5F - top) * 16 / size);
                opaque[y + 1][x + 1] = sx >= 0 && sx < 16 && sy >= 0 && sy < 16
                    && (mask[sy * 16 + sx] & 255) > 32;
            }
        }
        List<Span> spans = new ArrayList<>();
        for (int y = -1; y <= 16; y++) {
            int start = -1;
            int previous = 0;
            for (int x = -1; x <= 17; x++) {
                int strength = x == 17 ? 0 : strength(x, y, opaque);
                if (strength != previous) {
                    if (previous > 0) spans.add(new Span(start, x, y, previous));
                    start = x;
                    previous = strength;
                }
            }
        }
        return List.copyOf(spans);
    }

    public static List<Span> createFallback(int size, float left, float top) {
        List<Span> spans = new ArrayList<>();
        float centerX = left + size / 2.0F;
        float centerY = top + size / 2.0F;
        float radius = size / 2.0F + 2.0F;
        for (int y = -1; y <= 16; y++) {
            int start = -1;
            int previous = 0;
            for (int x = -1; x <= 17; x++) {
                float dx = x + 0.5F - centerX;
                float dy = y + 0.5F - centerY;
                float fade = Math.max(0.0F, 1.0F - (float) Math.sqrt(dx * dx + dy * dy) / radius);
                fade = fade * fade * (3.0F - 2.0F * fade);
                int strength = x == 17 ? 0 : Math.round(STRENGTH_LEVELS * 0.22F * fade);
                if (strength != previous) {
                    if (previous > 0) spans.add(new Span(start, x, y, previous));
                    start = x;
                    previous = strength;
                }
            }
        }
        return List.copyOf(spans);
    }

    public static void clipBounds(int[] bounds, int x, int y) {
        if (y < 17 && y + 16 > -1) {
            if (x <= -1 && x + 16 > -1) bounds[0] = 0;
            if (x <= 16 && x + 16 > 16) bounds[2] = 16;
        }
        if (x < 17 && x + 16 > -1) {
            if (y <= -1 && y + 16 > -1) bounds[1] = 0;
            if (y <= 16 && y + 16 > 16) bounds[3] = 16;
        }
    }

    private static int strength(int x, int y, boolean[][] opaque) {
        if (opaque[y + 1][x + 1]) return 0;
        int nearest = 10;
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                int sx = x + dx, sy = y + dy;
                if (sx >= -1 && sx <= 16 && sy >= -1 && sy <= 16 && opaque[sy + 1][sx + 1])
                    nearest = Math.min(nearest, dx * dx + dy * dy);
            }
        }
        float distance = (float) Math.sqrt(nearest);
        float fade = Math.max(0.0F, Math.min(1.0F, (3.0F - distance) / 2.0F));
        fade = fade * fade * (3.0F - 2.0F * fade);
        return Math.round(STRENGTH_LEVELS * 0.45F * fade);
    }

    public record Span(int left, int right, int y, int strength) {}
}
