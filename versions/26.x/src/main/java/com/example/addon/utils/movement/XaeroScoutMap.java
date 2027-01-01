package com.example.addon.utils.movement;

import com.example.addon.modules.movement.RocketPilot;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.List;
import java.util.UUID;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;
import xaero.map.MapProcessor;
import xaero.map.WorldMapSession;
import xaero.map.gui.IRightClickableElement;
import xaero.map.gui.dropdown.rightclick.RightClickOption;

/** Only accessed when Xaero's World Map is installed. */
public final class XaeroScoutMap implements AreaScout.Coverage {
    private final MapProcessor processor;
    private final int layer;
    private final Path file;

    private XaeroScoutMap(MapProcessor processor) {
        this.processor = processor;
        layer = processor.getCurrentCaveLayer();
        String identity = String.join("\0", processor.getCurrentWorldId(), processor.getCurrentDimId(),
            processor.getCurrentMWId());
        UUID key = UUID.nameUUIDFromBytes(identity.getBytes(StandardCharsets.UTF_8));
        file = FabricLoader.getInstance().getConfigDir().resolve("tim").resolve("area-scout").resolve(key + ".txt");
    }

    public static void addTargetOption(List<RightClickOption> options, IRightClickableElement map,
                                       RocketPilot pilot, int x, int z, String label, RocketPilot.FlightPattern pattern) {
        options.add(new RightClickOption(label, options.size(), map) {
            @Override
            public void onAction(Screen screen) {
                pilot.startMapFlight(pattern, x, z);
            }
        });
    }

    public static boolean viewing(Object world, Object dimension) {
        return viewedMap(world, dimension) != null;
    }

    private static MapProcessor viewedMap(Object world, Object dimension) {
        WorldMapSession session = WorldMapSession.getCurrentSession();
        MapProcessor map = session == null ? null : session.getMapProcessor();
        return map != null && map.getWorld() == world && map.isMapWorldUsable() && !map.isWaitingForWorldUpdate()
            && dimension.equals(map.getMapWorld().getCurrentDimensionId()) ? map : null;
    }

    public static XaeroScoutMap current(Object world, Object dimension) {
        MapProcessor map = viewedMap(world, dimension);
        if (map == null
            || !map.getMapSaveLoad().isRegionDetectionComplete() || map.getCurrentWorldId() == null
            || map.getCurrentDimId() == null || map.getCurrentMWId() == null) {
            throw new IllegalStateException("Wait for Xaero's World Map to load the player's dimension.");
        }
        return new XaeroScoutMap(map);
    }

    public boolean sameMap(XaeroScoutMap other) {
        return processor == other.processor && layer == other.layer && file.equals(other.file);
    }

    public void save(ScoutQueue queue) throws IOException {
        queue.save(file);
    }

    public ScoutQueue load() throws IOException {
        return ScoutQueue.load(file);
    }

    @Override
    public BitSet read(int x, int z, boolean requestLoad) {
        var region = processor.getLeafMapRegion(layer, x, z, false);
        if (region == null) {
            if (!processor.regionDetectionExists(layer, x, z)) return new BitSet();
            if (!requestLoad) return null;
            region = processor.getLeafMapRegion(layer, x, z, true);
            if (region == null) return null;
        }
        int state = region.getLoadState();
        if (state < 2) {
            if (requestLoad && region.canRequestReload_unsynced()) {
                processor.getMapSaveLoad().requestLoad(region, "Tim Area Scout", false);
            }
            return null;
        }
        BitSet bits = new BitSet(1024);
        for (int cx = 0; cx < 8; cx++) {
            for (int cz = 0; cz < 8; cz++) {
                var group = region.getChunk(cx, cz);
                if (group == null) continue;
                for (int tx = 0; tx < 4; tx++) {
                    for (int tz = 0; tz < 4; tz++) {
                        var tile = group.getTile(tx, tz);
                        // Xaero retains per-block heights in its texture cache after unloading full tiles.
                        boolean mapped = tile != null && tile.isLoaded();
                        if (!mapped && state > 2 && group.hasHadTerrain()) {
                            var texture = group.getLeafTexture();
                            if (texture == null) return null;
                            for (int i = 0; i < 256 && !mapped; i++) {
                                mapped = texture.getHeight(tx * 16 + (i & 15), tz * 16 + (i >> 4)) != Short.MAX_VALUE;
                            }
                        }
                        if (mapped) bits.set((cz * 4 + tz) * 32 + cx * 4 + tx);
                    }
                }
            }
        }
        if (region.getLoadState() != state || (bits.isEmpty() && region.hasHadTerrain())) return null;
        return bits;
    }
}
