package com.example.addon.utils;

import java.util.UUID;
import java.util.function.Consumer;

import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.orbit.EventPriority;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;

public final class StorageHighlights {
    public static final StorageHighlights INSTANCE = new StorageHighlights();
    public static final int GENERAL = 0;
    public static final int SPECIAL = 1;
    public static final int VALUABLE = 2;

    private sealed interface Target permits BlockTarget, EntityTarget {}
    private record BlockTarget(BlockPos pos) implements Target {}
    private record EntityTarget(UUID id) implements Target {}
    private record Key(Target target, boolean beam) {}
    private final HighlightQueue<Key> queue = new HighlightQueue<>();

    private StorageHighlights() {}

    public void highlight(BlockPos pos, AABB box, int priority, String source, Consumer<AABB> render) {
        submit(pos, box, priority, source, false, render);
    }

    public void beam(BlockPos pos, AABB box, int priority, String source, Consumer<AABB> render) {
        submit(pos, box, priority, source, true, render);
    }

    public void highlightEntity(UUID id, AABB box, int priority, String source, Consumer<AABB> render) {
        queue.submit(new Key(new EntityTarget(id), false), priority, source + ":" + id, () -> render.accept(box));
    }

    public void beamEntity(UUID id, AABB box, int priority, String source, Consumer<AABB> render) {
        queue.submit(new Key(new EntityTarget(id), true), priority, source + ":" + id, () -> render.accept(box));
    }

    public void after(Runnable render) {
        queue.after(render);
    }

    public boolean paired(BlockPos first, BlockPos second) {
        return second.equals(adjacentChest(first));
    }

    private void submit(BlockPos pos, AABB box, int priority, String source, boolean beam, Consumer<AABB> render) {
        BlockPos neighbor = adjacentChest(pos);
        BlockPos key = containerKey(pos, neighbor);
        AABB fullBox = neighbor == null ? box : new AABB(
            box.minX + Math.min(0, neighbor.getX() - pos.getX()),
            box.minY, box.minZ + Math.min(0, neighbor.getZ() - pos.getZ()),
            box.maxX + Math.max(0, neighbor.getX() - pos.getX()),
            box.maxY, box.maxZ + Math.max(0, neighbor.getZ() - pos.getZ()));
        queue.submit(new Key(new BlockTarget(key), beam), priority, source + ":" + pos.getX() + ":" + pos.getY() + ":" + pos.getZ(),
            () -> render.accept(fullBox));
    }

    public BlockPos containerKey(BlockPos pos) {
        return containerKey(pos, adjacentChest(pos));
    }

    private BlockPos containerKey(BlockPos pos, BlockPos neighbor) {
        return neighbor != null && neighbor.compareTo(pos) < 0 ? neighbor : pos.immutable();
    }

    public BlockPos adjacentChest(BlockPos pos) {
        var world = MeteorClient.mc.level;
        if (world == null || !world.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) return null;
        BlockState state = world.getBlockState(pos);
        if (!(state.getBlock() instanceof ChestBlock)) return null;
        ChestType type = state.getValue(ChestBlock.TYPE);
        if (type == ChestType.SINGLE) return null;
        Direction facing = state.getValue(ChestBlock.FACING);
        BlockPos neighbor = pos.relative(type == ChestType.LEFT ? facing.getClockWise() : facing.getCounterClockWise());
        if (!world.getChunkSource().hasChunk(neighbor.getX() >> 4, neighbor.getZ() >> 4)) return null;
        BlockState other = world.getBlockState(neighbor);
        if (other.getBlock() != state.getBlock() || other.getValue(ChestBlock.FACING) != facing
            || other.getValue(ChestBlock.TYPE) == ChestType.SINGLE || other.getValue(ChestBlock.TYPE) == type) return null;
        return neighbor;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    private void onRender(Render3DEvent event) {
        queue.flush();
    }
}
