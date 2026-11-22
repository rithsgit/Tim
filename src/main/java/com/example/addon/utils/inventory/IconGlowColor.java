package com.example.addon.utils.inventory;

public final class IconGlowColor {
    private final long[] weights = new long[6];
    private final long[] reds = new long[6];
    private final long[] greens = new long[6];
    private final long[] blues = new long[6];
    private long red, green, blue, alpha, colorfulAlpha;

    public void add(int[] pixels, int tint) {
        for (int pixel : pixels) {
            int a = pixel >>> 24;
            if (a == 0) continue;
            int r = ((pixel >> 16) & 255) * ((tint >> 16) & 255) / 255;
            int g = ((pixel >> 8) & 255) * ((tint >> 8) & 255) / 255;
            int b = (pixel & 255) * (tint & 255) / 255;
            red += (long) r * a;
            green += (long) g * a;
            blue += (long) b * a;
            alpha += a;

            int max = Math.max(r, Math.max(g, b));
            int min = Math.min(r, Math.min(g, b));
            int chroma = max - min;
            if (chroma < 20 || max < 32) continue;
            int sector;
            if (max == r) sector = g >= b ? 0 : 5;
            else if (max == g) sector = r >= b ? 1 : 2;
            else sector = g >= r ? 3 : 4;
            long weight = (long) a * chroma;
            weights[sector] += weight;
            reds[sector] += r * weight;
            greens[sector] += g * weight;
            blues[sector] += b * weight;
            colorfulAlpha += a;
        }
    }

    public boolean hasPixels() {
        return alpha > 0;
    }

    public int color() {
        if (!hasPixels()) throw new IllegalStateException("Cannot choose a glow color without visible pixels");
        long r = red, g = green, b = blue, weight = alpha;
        if (colorfulAlpha * 5 >= alpha) {
            int best = 0;
            for (int i = 1; i < weights.length; i++) {
                if (weights[i] > weights[best]) best = i;
            }
            if (weights[best] > 0) {
                r = reds[best];
                g = greens[best];
                b = blues[best];
                weight = weights[best];
            }
        }
        int rr = (int) (r / weight), gg = (int) (g / weight), bb = (int) (b / weight);
        int max = Math.max(rr, Math.max(gg, bb));
        if (max == 0) return 0x999999;
        if (max < 128) {
            rr = rr * 128 / max;
            gg = gg * 128 / max;
            bb = bb * 128 / max;
        }
        rr += (255 - rr) / 4;
        gg += (255 - gg) / 4;
        bb += (255 - bb) / 4;
        return rr << 16 | gg << 8 | bb;
    }

    public static int contrast(int color, int background) {
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        int br = background >> 16 & 255, bg = background >> 8 & 255, bb = background & 255;
        int dr = r - br, dg = g - bg, db = b - bb;
        if (dr * dr + dg * dg + db * db > 125 * 125) return color;
        if ((br * 299 + bg * 587 + bb * 114) / 1000 < 160) {
            r += (255 - r) / 3;
            g += (255 - g) / 3;
            b += (255 - b) / 3;
        } else {
            r = r * 3 / 4;
            g = g * 3 / 4;
            b = b * 3 / 4;
        }
        return r << 16 | g << 8 | b;
    }
}
