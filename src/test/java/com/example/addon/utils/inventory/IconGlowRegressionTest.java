package com.example.addon.utils.inventory;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

public final class IconGlowRegressionTest {
    @Test
    void silhouetteAndEdges() {
        byte[] mask = new byte[256];
        mask[8 * 16 + 8] = (byte) 255;
        List<IconGlowShape.Span> glow = IconGlowShape.create(mask, 16, 0, 0);
        check(strengthAt(glow, 9, 8) == 14, "silhouette strength should be gentler");
        check(strengthAt(glow, 8, 8) == 0, "silhouette must not cover opaque pixels");
        check(IconGlowShape.create(new byte[256], 10, 3, 3).isEmpty(), "empty masks must not glow");

        Arrays.fill(mask, (byte) 255);
        glow = IconGlowShape.create(mask, 16, 0, 0);
        check(strengthAt(glow, -1, 8) > 0 && strengthAt(glow, 16, 8) > 0,
            "large icons should have a glow at both horizontal slot edges");
        check(strengthAt(glow, 8, -1) > 0 && strengthAt(glow, 8, 16) > 0,
            "large icons should have a glow at both vertical slot edges");
        check(glow.stream().allMatch(s -> s.left() >= -1 && s.right() <= 17 && s.y() >= -1 && s.y() <= 16),
            "glow must not extend beyond the one-pixel margin");
    }

    @Test
    void fallback() {
        for (int size : new int[] {5, 10, 16}) {
            for (float left : new float[] {0, (16 - size) / 2.0F, 16 - size}) {
                for (float top : new float[] {0, (16 - size) / 2.0F, 16 - size}) {
                    List<IconGlowShape.Span> glow = IconGlowShape.createFallback(size, left, top);
                    check(!glow.isEmpty(), "fallback should be visible");
                    int x = (int) (left + size / 2.0F);
                    int y = (int) (top + size / 2.0F);
                    int max = glow.stream().mapToInt(IconGlowShape.Span::strength).max().orElseThrow();
                    check(strengthAt(glow, x, y) == max && max <= 7,
                        "fallback must be centered and gentler than the silhouette");
                }
            }
        }
    }

    @Test
    void neighboringSlots() {
        int[] spaced = {-1, -1, 17, 17};
        IconGlowShape.clipBounds(spaced, 18, 0);
        check(Arrays.equals(spaced, new int[] {-1, -1, 17, 17}), "a normal slot gap should retain the halo");
        for (int x = -17; x <= 17; x++) {
            for (int y = -17; y <= 17; y++) {
                if (x < 16 && x + 16 > 0 && y < 16 && y + 16 > 0) continue;
                int[] bounds = {-1, -1, 17, 17};
                IconGlowShape.clipBounds(bounds, x, y);
                for (int py = bounds[1]; py < bounds[3]; py++) {
                    for (int px = bounds[0]; px < bounds[2]; px++) {
                        check(!(px >= x && px < x + 16 && py >= y && py < y + 16),
                            "glow must not overlap a neighboring slot");
                    }
                }
            }
        }
    }

    @Test
    void colors() {
        IconGlowColor mixed = new IconGlowColor();
        mixed.add(new int[] {0xffff0000, 0xffff0000, 0xff00ff00, 0x000000ff}, -1);
        int selected = mixed.color();
        check((selected >> 16 & 255) > (selected >> 8 & 255) * 2,
            "a prominent red should not be muddied by green or transparent pixels");
        check((selected >> 8 & 255) > 0, "the selected color should be softly lightened");

        IconGlowColor tinted = new IconGlowColor();
        tinted.add(new int[] {0xffffffff}, 0xff2080ff);
        int tintColor = tinted.color();
        check((tintColor & 255) > (tintColor >> 8 & 255)
            && (tintColor >> 8 & 255) > (tintColor >> 16 & 255), "tints should affect the selected color");

        IconGlowColor neutral = new IconGlowColor();
        neutral.add(new int[] {0xff808080, 0xff808080, 0xff808080, 0xff808080, 0xff808080, 0xffff0000}, -1);
        int neutralColor = neutral.color();
        check(Math.abs((neutralColor >> 16 & 255) - (neutralColor >> 8 & 255)) < 40,
            "a small colored detail should not dominate a neutral icon");
        IconGlowColor transparent = new IconGlowColor();
        transparent.add(new int[] {0x00ffffff}, -1);
        check(!transparent.hasPixels(), "transparent sprites should use the fallback");

        int red = 0xff4040;
        int redOnRed = IconGlowColor.contrast(red, 0x993333);
        check((redOnRed >> 8 & 255) > (red >> 8 & 255),
            "similar dark shulker colors should lighten the glow");
        check(IconGlowColor.contrast(0xf0f0f0, 0xffffff) < 0xf0f0f0,
            "similar light shulker colors should darken the glow");
        check(IconGlowColor.contrast(red, 0x2020a0) == red,
            "distinct colors should not be adjusted");
    }

    private static int strengthAt(List<IconGlowShape.Span> spans, int x, int y) {
        return spans.stream().filter(s -> s.y() == y && s.left() <= x && x < s.right())
            .mapToInt(IconGlowShape.Span::strength).findFirst().orElse(0);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
