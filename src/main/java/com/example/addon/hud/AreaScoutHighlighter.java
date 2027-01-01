package com.example.addon.hud;

import java.util.Arrays;
import java.util.List;

import com.example.addon.modules.movement.RocketPilot;
import com.example.addon.utils.movement.ScoutQueueOverlay;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.registry.RegistryKey;
import net.minecraft.text.Text;
import net.minecraft.world.World;
import xaero.map.highlight.ChunkHighlighter;

public final class AreaScoutHighlighter extends ChunkHighlighter {
    public AreaScoutHighlighter() {
        super(true);
    }

    private RocketPilot pilot() {
        var modules = Modules.get();
        return modules == null ? null : modules.get(RocketPilot.class);
    }

    private int color(RegistryKey<World> dimension, int x, int z) {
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
    protected int[] getColors(RegistryKey<World> dimension, int x, int z) {
        int color = color(dimension, x, z);
        if (color == 0) return null;
        Arrays.fill(resultStore, color);
        return resultStore;
    }

    @Override
    public int calculateRegionHash(RegistryKey<World> dimension, int x, int z) {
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
    public boolean regionHasHighlights(RegistryKey<World> dimension, int x, int z) {
        return calculateRegionHash(dimension, x, z) != 0;
    }

    @Override
    public boolean chunkIsHighlit(RegistryKey<World> dimension, int x, int z) {
        return color(dimension, x, z) != 0;
    }

    @Override
    public Text getChunkHighlightSubtleTooltip(RegistryKey<World> dimension, int x, int z) {
        if (!chunkIsHighlit(dimension, x, z)) return null;
        var pilot = pilot();
        return Text.literal(pilot != null && pilot.manualHighlight(dimension) != null ? "+ Manual" : "Area Scout");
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
