package com.example.addon.utils.movement;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.UUID;

import net.fabricmc.loader.api.FabricLoader;
import xaero.map.MapProcessor;
import xaero.map.WorldMapSession;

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

    public static XaeroScoutMap current(Object world, Object dimension) {
        WorldMapSession session = WorldMapSession.getCurrentSession();
        MapProcessor map = session == null ? null : session.getMapProcessor();
        if (map == null || map.getWorld() != world || !map.isMapWorldUsable() || map.isWaitingForWorldUpdate()
            || !dimension.equals(map.getMapWorld().getCurrentDimensionId())
            || !map.getMapSaveLoad().isRegionDetectionComplete() || map.getCurrentWorldId() == null
            || map.getCurrentDimId() == null || map.getCurrentMWId() == null) {
            throw new IllegalStateException("Wait for Xaero's World Map to load the player's dimension.");
        }
        return new XaeroScoutMap(map);
    }

    public boolean sameMap(XaeroScoutMap other) {
        return processor == other.processor && layer == other.layer && file.equals(other.file);
    }

    public void save(AreaScout.Area area) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, area.originX() + " " + area.originZ());
    }

    public AreaScout.Area load() throws IOException {
        if (Files.notExists(file)) throw new IOException("Use Create Area first.");
        String[] fields = Files.readString(file).strip().split(" ");
        if (fields.length != 2) throw new IOException("Invalid Area Scout origin. Recreate the area.");
        try {
            int x = Integer.parseInt(fields[0]), z = Integer.parseInt(fields[1]);
            if (Math.abs((long) x) <= 30_000_000 && Math.abs((long) z) <= 30_000_000)
                return new AreaScout.Area(x, z);
        } catch (NumberFormatException ex) {
            throw new IOException("Invalid Area Scout coordinates.", ex);
        }
        throw new IOException("Area Scout origin is outside the world.");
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
