package com.example.addon.hud;

import java.util.Arrays;
import java.util.List;

import com.example.addon.modules.movement.RocketPilot;
import com.example.addon.modules.movement.RocketPilot.ScoutOverlay;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.registry.RegistryKey;
import net.minecraft.text.Text;
import net.minecraft.world.World;
import xaero.map.highlight.ChunkHighlighter;

public final class AreaScoutHighlighter extends ChunkHighlighter {
    public AreaScoutHighlighter() {
        super(true);
    }

    private ScoutOverlay overlay(RegistryKey<World> dimension) {
        var modules = Modules.get();
        RocketPilot pilot = modules == null ? null : modules.get(RocketPilot.class);
        ScoutOverlay overlay = pilot == null ? null : pilot.scoutOverlay();
        return overlay != null && dimension.equals(overlay.dimension()) ? overlay : null;
    }

    private int color(RegistryKey<World> dimension, int x, int z) {
        var overlay = overlay(dimension);
        if (overlay == null || !overlay.area().contains(x, z)) return 0;
        var area = overlay.area();
        var target = overlay.target();
        if (target != null && x == target.x() && z == target.z()) return 0xffffd700;
        if (!overlay.showOutline()) return 0;
        if (x == area.originX() >> 4 && z == area.originZ() >> 4) return 0xffb060ff;
        return x == area.minX() || x == area.maxX() || z == area.minZ() || z == area.maxZ() ? overlay.outlineColor() : 0;
    }

    @Override
    protected int[] getColors(RegistryKey<World> dimension, int x, int z) {
        int color = color(dimension, x, z);
        if (color == 0) return null;
        Arrays.fill(resultStore, color);
        return resultStore;
    }

    @Override
    public int calculateRegionHash(RegistryKey<World> dimension, int x, int z) {
        var overlay = overlay(dimension);
        if (overlay == null) return 0;
        var area = overlay.area();
        var target = overlay.target();
        int marker = target != null && target.x() >> 5 == x && target.z() >> 5 == z
            ? 1 + (target.x() & 31) + 32 * (target.z() & 31) : 0;
        if (!overlay.showOutline()) return marker;
        int left = area.minX() >> 5, right = area.maxX() >> 5;
        int top = area.minZ() >> 5, bottom = area.maxZ() >> 5;
        if (x < left || x > right || z < top || z > bottom) return 0;
        boolean origin = x == area.originX() >> 9 && z == area.originZ() >> 9;
        boolean boundary = overlay.outlineColor() != 0 && (x == left || x == right || z == top || z == bottom);
        if (!origin && !boundary) return marker;
        int hash = 31 * (31 * area.hashCode() + marker) + (boundary ? overlay.outlineColor() : 0);
        return hash == 0 ? -1 : hash;
    }

    @Override
    public boolean regionHasHighlights(RegistryKey<World> dimension, int x, int z) {
        return calculateRegionHash(dimension, x, z) != 0;
    }

    @Override
    public boolean chunkIsHighlit(RegistryKey<World> dimension, int x, int z) {
        return color(dimension, x, z) != 0;
    }

    @Override
    public Text getChunkHighlightSubtleTooltip(RegistryKey<World> dimension, int x, int z) {
        return chunkIsHighlit(dimension, x, z) ? Text.literal("Area Scout") : null;
    }

    @Override
    public Text getChunkHighlightBluntTooltip(RegistryKey<World> dimension, int x, int z) { return null; }
    @Override
    public Text getBlockHighlightSubtleTooltip(RegistryKey<World> dimension, int x, int z) { return null; }
    @Override
    public Text getBlockHighlightBluntTooltip(RegistryKey<World> dimension, int x, int z) { return null; }
    @Override
    public void addMinimapBlockHighlightTooltips(List<Text> list, RegistryKey<World> dimension, int x, int z, int width) {}
}
