package com.example.addon.utils.movement;

public final class SafeWalkSupport {
    private SafeWalkSupport() {
    }

    public static boolean pausedForTweakerPath(boolean surfacePathActive, boolean enderChestPathActive) {
        return surfacePathActive || enderChestPathActive;
    }

}
