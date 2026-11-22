package com.example.addon.hud;

final class DayDreamState {
    private static final long FRAME_NANOS = 500_000_000L;

    private long idleSince;
    private long observedInput;
    private long started;
    private boolean played;

    void reset(long now, long input) {
        idleSince = now;
        observedInput = input;
        played = false;
    }

    boolean observeInput(long now, long input, boolean held) {
        if (input == observedInput && !held) return false;
        observedInput = input;
        idleSince = now;
        played = false;
        return true;
    }

    boolean ready(long now, long delayNanos) {
        return !played && now - idleSince >= delayNanos;
    }

    void start(long now) {
        started = now;
        played = true;
    }

    boolean secondFrame(long now) {
        return (now - started) / FRAME_NANOS % 2 != 0;
    }
}
