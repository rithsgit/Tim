package com.example.addon.modules.exploration;

import com.example.addon.utils.GameApi;
import com.example.addon.modules.exploration.LandmarkAssistant.Kind;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import java.util.ArrayList;
import java.util.List;
import static meteordevelopment.meteorclient.MeteorClient.mc;

final class LandmarkScan {
    private final List<LandmarkTracker> trackers = new ArrayList<>();
    private final List<LandmarkTracker> pending = new ArrayList<>();
    private int radius, budget;

    static Object world() { return mc.level; }
    static boolean inGame() { return GameApi.screen(mc) == null; }
    static boolean allowed(Kind kind) {
        var dimension = mc.level.dimension();
        return switch (kind) {
            case EndCity -> dimension.equals(Level.END);
            default -> dimension.equals(Level.OVERWORLD);
        };
    }

    static void renderFocus(Render3DEvent event, LandmarkFindings.Target target) {
        if (target == null) return;
        int x = target.x(), y = target.y(), z = target.z();
        event.renderer.box(x, y, z, x + 1, y + 1, z + 1, new Color(255, 205, 60, 55),
            new Color(255, 205, 60), ShapeMode.Both, 0);
    }

    void clear() {
        trackers.clear();
        pending.clear();
        radius = 0;
    }

    void add(LandmarkTracker tracker) {
        trackers.add(tracker);
        radius = Math.max(radius, tracker.scanRange());
    }

    void invalidate(BlockPos pos) {
        ChunkPos chunk = new ChunkPos(pos.getX() >> 4, pos.getZ() >> 4);
        for (var tracker : trackers) tracker.visited.remove(chunk);
    }

    void run() {
        if (trackers.isEmpty()) return;
        int cx = mc.player.blockPosition().getX() >> 4, cz = mc.player.blockPosition().getZ() >> 4;
        for (var tracker : trackers) {
            int r = tracker.scanRange();
            tracker.visited.removeIf(cp -> {
                int dx = cp.x() - cx, dz = cp.z() - cz;
                return dx * dx + dz * dz > r * r || !mc.level.getChunkSource().hasChunk(cp.x(), cp.z());
            });
        }
        budget = 10;
        for (int d = 0; d <= radius && budget > 0; d++) {
            for (int x = -d; x <= d && budget > 0; x++) {
                visit(cx, cz, x, -d);
                if (d > 0) visit(cx, cz, x, d);
            }
            for (int z = 1 - d; z < d && budget > 0; z++) {
                visit(cx, cz, -d, z);
                visit(cx, cz, d, z);
            }
        }
    }

    private void visit(int cx, int cz, int dx, int dz) {
        int distance = dx * dx + dz * dz;
        if (budget == 0 || distance > radius * radius) return;
        int x = cx + dx, z = cz + dz;
        if (!mc.level.getChunkSource().hasChunk(x, z)) return;
        ChunkPos cp = new ChunkPos(x, z);
        pending.clear();
        for (var tracker : trackers) {
            int r = tracker.scanRange();
            if (distance <= r * r && tracker.visited.add(cp)) pending.add(tracker);
        }
        if (pending.isEmpty()) return;
        budget--;
        for (var block : mc.level.getChunk(x, z).getBlockEntities().values()) {
            for (var tracker : pending) tracker.scanBlock(block);
        }
    }
}
