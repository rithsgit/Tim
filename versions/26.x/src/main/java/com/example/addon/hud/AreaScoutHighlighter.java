package com.example.addon.hud;

import java.util.Arrays;
import java.util.List;

import com.example.addon.modules.movement.RocketPilot;
import com.example.addon.utils.movement.ScoutQueueOverlay;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.resources.ResourceKey;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import xaero.map.highlight.ChunkHighlighter;

public final class AreaScoutHighlighter extends ChunkHighlighter {
    public AreaScoutHighlighter() {
        super(true);
    }

    private RocketPilot pilot() {
        var modules = Modules.get();
        return modules == null ? null : modules.get(RocketPilot.class);
    }

    private int color(ResourceKey<Level> dimension, int x, int z) {
        var pilot = pilot();
        if (pilot == null) return 0;
        var marker = pilot.manualHighlight(dimension);
        if (marker != null && marker.inChunk(x, z)) return 0xffffffcc;
        var overlay = pilot.scoutOverlay();
        if (overlay == null || !dimension.equals(overlay.dimension())) return 0;
        return ScoutQueueOverlay.color(overlay.queue(), overlay.target(), overlay.showOutline(), overlay.outlineColor(),
            overlay.showQueue(), overlay.colorQueue(), x, z);
    }

    @Override
    protected int[] getColors(ResourceKey<Level> dimension, int x, int z) {
        int color = color(dimension, x, z);
        if (color == 0) return null;
        Arrays.fill(resultStore, color);
        return resultStore;
    }

    @Override
    public int calculateRegionHash(ResourceKey<Level> dimension, int x, int z) {
        var pilot = pilot();
        if (pilot == null) return 0;
        var marker = pilot.manualHighlight(dimension);
        if (marker != null) return marker.regionHash(x, z);
        var overlay = pilot.scoutOverlay();
        if (overlay == null || !dimension.equals(overlay.dimension())) return 0;
        return ScoutQueueOverlay.regionHash(overlay.queue(), overlay.target(), overlay.showOutline(), overlay.outlineColor(),
            overlay.showQueue(), overlay.colorQueue(), x, z);
    }

    @Override
    public boolean regionHasHighlights(ResourceKey<Level> dimension, int x, int z) {
        return calculateRegionHash(dimension, x, z) != 0;
    }

    @Override
    public boolean chunkIsHighlit(ResourceKey<Level> dimension, int x, int z) {
        return color(dimension, x, z) != 0;
    }

    @Override
    public Component getChunkHighlightSubtleTooltip(ResourceKey<Level> dimension, int x, int z) {
        if (!chunkIsHighlit(dimension, x, z)) return null;
        var pilot = pilot();
        return Component.literal(pilot != null && pilot.manualHighlight(dimension) != null ? "+ Manual" : "Area Scout");
    }

    @Override
    public Component getChunkHighlightBluntTooltip(ResourceKey<Level> dimension, int x, int z) { return null; }
    @Override
    public Component getBlockHighlightSubtleTooltip(ResourceKey<Level> dimension, int x, int z) { return null; }
    @Override
    public Component getBlockHighlightBluntTooltip(ResourceKey<Level> dimension, int x, int z) { return null; }
    @Override
    public void addMinimapBlockHighlightTooltips(List<Component> list, ResourceKey<Level> dimension, int x, int z, int width) {}
}
