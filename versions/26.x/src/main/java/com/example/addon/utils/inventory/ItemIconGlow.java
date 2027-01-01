package com.example.addon.utils.inventory;

import com.example.addon.utils.GameApi;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import com.example.addon.mixin.ItemRenderLayerAccessor;
import com.example.addon.mixin.ItemRenderStateAccessor;
import com.example.addon.mixin.SpriteContentsAccessor;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.core.Direction;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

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
        boolean valid = true;
        Minecraft client = Minecraft.getInstance();
        ItemStackRenderState state = new ItemStackRenderState();
        client.getItemModelResolver().updateForTopItem(state, stack, ItemDisplayContext.GUI, client.level, client.player, 0);
        ItemRenderStateAccessor accessor = (ItemRenderStateAccessor) (Object) state;
        boolean flat = !state.isEmpty() && !state.usesBlockLight();
        for (int i = 0; flat && i < accessor.tim$getLayerCount(); i++) {
            ItemStackRenderState.LayerRenderState layer = accessor.tim$getLayers()[i];
            ItemRenderLayerAccessor layerAccessor = (ItemRenderLayerAccessor) (Object) layer;
            if (layerAccessor.tim$getSpecialRenderer() != null
                || !layerAccessor.tim$getTransform().equals(ItemTransform.NO_TRANSFORM)
                || !layerAccessor.tim$getLocalTransform().equals(new org.joml.Matrix4f())) {
                flat = false;
                break;
            }
            boolean layerFound = false;
            for (var quad : GameApi.quads(layer)) {
                if (!isFlatQuad(quad)) {
                    flat = false;
                    break;
                }
                if (quad.direction() != Direction.NORTH && quad.direction() != Direction.SOUTH) continue;
                if (!isFullFace(quad) || !hasStandardUV(quad)) {
                    flat = false;
                    break;
                }
                var material = quad.materialInfo();
                int index = material.tintIndex();
                int tint = index >= 0 && index < layer.tintLayers().size() ? layer.tintLayers().getInt(index) : -1;
                var sprite = material.sprite().contents();
                if (sprite != null && seen.add(new Layer(sprite, tint))) {
                    Sample sample = samples.computeIfAbsent(sprite, ItemIconGlow::sample);
                    valid &= sample.valid();
                    color.add(sample.pixels(), tint);
                    for (int j = 0; j < mask.length; j++) {
                        if ((sample.mask()[j] & 255) > (mask[j] & 255)) mask[j] = sample.mask()[j];
                    }
                }
                layerFound = true;
            }
            if (!layerFound) flat = false;
        }
        Optional<Glow> glow = Optional.of(!flat || !valid || !color.hasPixels()
            ? new Glow(0xd0d0d0, IconGlowShape.createFallback(size, left, top))
            : new Glow(
                color.color(),
                IconGlowShape.create(mask, size, left, top)
            ));
        glows.put(stack, new CachedGlow(now, size, left, top, glow));
        return glow;
    }

    private static boolean isFlatQuad(BakedQuad quad) {
        for (int i = 0; i < 4; i++) {
            float z = quad.position(i).z();
            if (!Float.isFinite(z) || z < 0.4687F || z > 0.5313F) return false;
        }
        return true;
    }

    private static boolean isFullFace(BakedQuad quad) {
        int corners = 0;
        for (int i = 0; i < 4; i++) {
            float x = quad.position(i).x(), y = quad.position(i).y();
            int cx = Math.abs(x) < 0.0001F ? 0 : Math.abs(x - 1) < 0.0001F ? 1 : -1;
            int cy = Math.abs(y) < 0.0001F ? 0 : Math.abs(y - 1) < 0.0001F ? 1 : -1;
            if (cx < 0 || cy < 0) return false;
            corners |= 1 << (cx + 2 * cy);
        }
        return corners == 15;
    }

    private static boolean hasStandardUV(BakedQuad quad) {
        var sprite = quad.materialInfo().sprite();
        for (int i = 0; i < 4; i++) {
            var position = quad.position(i);
            long uv = quad.packedUV(i);
            if (!IconGlowShape.hasStandardUV(position.x(), position.y(),
                Float.intBitsToFloat((int) (uv >>> 32)), Float.intBitsToFloat((int) uv),
                sprite.getU0(), sprite.getU1(), sprite.getV0(), sprite.getV1())) return false;
        }
        return true;
    }

    private static Sample sample(SpriteContents sprite) {
        NativeImage image = ((SpriteContentsAccessor) (Object) sprite).tim$getImage();
        int width = Math.min(sprite.width(), image.getWidth());
        int height = Math.min(sprite.height(), image.getHeight());
        byte[] mask = new byte[256];
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int px = Math.min(width - 1, (2 * x + 1) * width / 32);
                int py = Math.min(height - 1, (2 * y + 1) * height / 32);
                mask[y * 16 + x] = (byte) (image.getPixel(px, py) >>> 24);
            }
        }
        int stride = Math.max(1, (Math.max(width, height) + 63) / 64);
        int[] pixels = new int[((width + stride - 1) / stride) * ((height + stride - 1) / stride)];
        int index = 0;
        for (int y = 0; y < height; y += stride) {
            for (int x = 0; x < width; x += stride) {
                pixels[index++] = image.getPixel(x, y);
            }
        }
        return new Sample(pixels, mask, !sprite.isAnimated());
    }

    private record Layer(SpriteContents sprite, int tint) {}
    private record Sample(int[] pixels, byte[] mask, boolean valid) {}
    private record CachedGlow(long time, int size, float left, float top, Optional<Glow> glow) {}
    public record Glow(int color, List<IconGlowShape.Span> spans) {}
}
