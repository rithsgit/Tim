package com.example.addon.hud;

final class HudVisibility {
    private HudVisibility() {}

    static boolean showCount(boolean enabled, boolean hideEmpty, boolean inEditor, int count) {
        return enabled && (inEditor || !hideEmpty || count != 0);
    }

    static boolean showModule(boolean active, boolean hideInactive, boolean inEditor) {
        return inEditor || active || !hideInactive;
    }
}
