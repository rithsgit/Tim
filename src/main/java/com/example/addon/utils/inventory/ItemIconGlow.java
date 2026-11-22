package com.example.addon.utils.inventory;

import com.example.addon.utils.MinecraftCompat;

import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import com.example.addon.mixin.SpriteContentsAccessor;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.SpriteContents;
import net.minecraft.item.ItemStack;

public final class ItemIconGlow {
    private static final long CACHE_NANOS = 250_000_000L;
    private static final Map<SpriteContents, Sample> samples = new WeakHashMap<>();
    private static final Map<ItemStack, CachedGlow> glows = new WeakHashMap<>();

    private ItemIconGlow() {}

    public static Optional<Glow> glow(ItemStack stack, int size, float left, float top) {
        long now = System.nanoTime();
        CachedGlow cached = glows.get(stack);
        if (cached != null && now - cached.time() < CACHE_NANOS
            && cached.size() == size && cached.left() == left && cached.top() == top) return cached.glow();

        Set<Layer> seen = new HashSet<>();
        IconGlowColor color = new IconGlowColor();
        byte[] mask = new byte[256];
        boolean[] valid = {true};
        boolean flat = MinecraftCompat.collectFlatIconSprites(stack, (sprite, tint) -> {
            if (sprite == null || !seen.add(new Layer(sprite, tint))) return;
            Sample sample = samples.computeIfAbsent(sprite, ItemIconGlow::sample);
            if (!sample.valid()) valid[0] = false;
            color.add(sample.pixels(), tint);
            for (int i = 0; i < mask.length; i++) {
                if ((sample.mask()[i] & 255) > (mask[i] & 255)) mask[i] = sample.mask()[i];
            }
        });

        Optional<Glow> glow = Optional.of(!flat || !valid[0] || !color.hasPixels()
            ? new Glow(0xd0d0d0, IconGlowShape.createFallback(size, left, top))
            : new Glow(
                color.color(),
                IconGlowShape.create(mask, size, left, top)
            ));
        glows.put(stack, new CachedGlow(now, size, left, top, glow));
        return glow;
    }

    private static Sample sample(SpriteContents sprite) {
        NativeImage image = ((SpriteContentsAccessor) (Object) sprite).tim$getImage();
        int width = Math.min(sprite.getWidth(), image.getWidth());
        int height = Math.min(sprite.getHeight(), image.getHeight());
        byte[] mask = new byte[256];
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int px = Math.min(width - 1, (2 * x + 1) * width / 32);
                int py = Math.min(height - 1, (2 * y + 1) * height / 32);
                mask[y * 16 + x] = (byte) (image.getColorArgb(px, py) >>> 24);
            }
        }
        // Bound the work for high-resolution resource packs.
        int stride = Math.max(1, (Math.max(width, height) + 63) / 64);
        int[] pixels = new int[((width + stride - 1) / stride) * ((height + stride - 1) / stride)];
        int index = 0;
        for (int y = 0; y < height; y += stride) {
            for (int x = 0; x < width; x += stride) {
                pixels[index++] = image.getColorArgb(x, y);
            }
        }
        return new Sample(pixels, mask,
            image.getWidth() == width && image.getHeight() == height && sprite.getDistinctFrameCount().limit(2).count() <= 1);
    }

    private record Layer(SpriteContents sprite, int tint) {}
    private record Sample(int[] pixels, byte[] mask, boolean valid) {}
    private record CachedGlow(long time, int size, float left, float top, Optional<Glow> glow) {}
    public record Glow(int color, List<IconGlowShape.Span> spans) {}
}
