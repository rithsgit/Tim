package com.example.addon.utils;

import java.util.Objects;

public final class ContainerOpenTracker<T> {
    private static final long TIMEOUT_NANOS = 5_000_000_000L;
    private ContainerMemory.Key key;
    private String block;
    private T kind;
    private long time;

    public void interacted(ContainerMemory.Key key, String block, T kind, long now) {
        this.key = key;
        this.block = block;
        this.kind = kind;
        this.time = now;
    }

    public ContainerMemory.Key pendingKey() {
        return key;
    }

    public ContainerMemory.Key opened(String world, String dimension, String currentBlock, T screenKind, long now) {
        long elapsed = now - time;
        ContainerMemory.Key matched = key != null && kind != null && kind.equals(screenKind)
            && Objects.equals(key.world(), world) && Objects.equals(key.dimension(), dimension)
            && Objects.equals(block, currentBlock) && elapsed >= 0 && elapsed <= TIMEOUT_NANOS ? key : null;
        clear();
        return matched;
    }

    public void clear() {
        key = null;
        kind = null;
    }
}
