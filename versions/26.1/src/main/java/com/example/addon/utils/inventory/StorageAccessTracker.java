package com.example.addon.utils.inventory;

public final class StorageAccessTracker {
    public enum Kind { NONE, CHEST, SHULKER, HOPPER, DISPENSER }

    private static final long TIMEOUT_NANOS = 5_000_000_000L;
    private Kind pending = Kind.NONE;
    private long interactedAt;

    public void interacted(Kind kind, long now) {
        pending = kind;
        interactedAt = now;
    }

    public boolean opened(Kind kind, long now) {
        boolean matches = pending != Kind.NONE && pending == kind
            && now - interactedAt >= 0 && now - interactedAt <= TIMEOUT_NANOS;
        pending = Kind.NONE;
        return matches;
    }

    public void clear() {
        pending = Kind.NONE;
    }
}
