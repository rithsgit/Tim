package com.example.addon.hud;

import meteordevelopment.meteorclient.systems.hud.Hud;
import meteordevelopment.meteorclient.systems.hud.HudElement;

public final class HudTracking {
    private HudTracking() {}

    public static boolean isEnabled(Class<? extends HudElement> type) {
        Hud hud = Hud.get();
        if (hud == null) return false;
        for (HudElement element : hud) {
            if (type.isInstance(element) && element.isActive()) return true;
        }
        return false;
    }
}
