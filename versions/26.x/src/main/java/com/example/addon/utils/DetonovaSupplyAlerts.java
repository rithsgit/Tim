package com.example.addon.utils;

import java.util.EnumSet;

public final class DetonovaSupplyAlerts {
    public enum Alert {
        TNT,
        FireCharges,
        FlintDurability
    }

    private final EnumSet<Alert> warned = EnumSet.noneOf(Alert.class);
    private boolean hasSeenCharges;

    public EnumSet<Alert> update(int tnt, int charges, double flintPercent,
                                 int tntThreshold, int chargeThreshold, int durabilityThreshold) {
        EnumSet<Alert> current = EnumSet.noneOf(Alert.class);
        if (tnt <= tntThreshold) current.add(Alert.TNT);
        if (charges > 0) hasSeenCharges = true;
        if (hasSeenCharges && charges <= chargeThreshold) current.add(Alert.FireCharges);
        if (flintPercent >= 0 && flintPercent <= durabilityThreshold) current.add(Alert.FlintDurability);
        EnumSet<Alert> newlyLow = current.clone();
        newlyLow.removeAll(warned);
        warned.clear();
        warned.addAll(current);
        return newlyLow;
    }

    public void reset() {
        warned.clear();
        hasSeenCharges = false;
    }
}
