package com.example.addon.utils;

import java.util.EnumSet;
import org.junit.jupiter.api.Test;

import static com.example.addon.utils.DetonovaSupplyAlerts.Alert;
import static org.junit.jupiter.api.Assertions.assertEquals;

class DetonovaSupplyAlertsTest {
    @Test
    void warnsOnceAtThresholdAndRearmsAfterReplenishment() {
        DetonovaSupplyAlerts alerts = new DetonovaSupplyAlerts();
        assertEquals(EnumSet.noneOf(Alert.class), alerts.update(17, 9, 10.01, 16, 8, 10));
        assertEquals(EnumSet.allOf(Alert.class), alerts.update(16, 8, 10, 16, 8, 10));
        assertEquals(EnumSet.noneOf(Alert.class), alerts.update(0, 1, 0, 16, 8, 10));
        assertEquals(EnumSet.noneOf(Alert.class), alerts.update(17, 9, 11, 16, 8, 10));
        assertEquals(EnumSet.allOf(Alert.class), alerts.update(16, 8, 10, 16, 8, 10));
    }

    @Test
    void ignoresAbsentOptionalIgnitersAndResetRearmsWarnings() {
        DetonovaSupplyAlerts alerts = new DetonovaSupplyAlerts();
        assertEquals(EnumSet.of(Alert.TNT), alerts.update(0, 0, -1, 16, 8, 10));
        assertEquals(EnumSet.noneOf(Alert.class), alerts.update(0, 0, -1, 16, 8, 10));
        alerts.reset();
        assertEquals(EnumSet.of(Alert.TNT), alerts.update(0, 0, -1, 16, 8, 10));
    }

    @Test
    void warnsWhenPreviouslyAvailableChargesReachZeroThreshold() {
        DetonovaSupplyAlerts alerts = new DetonovaSupplyAlerts();
        assertEquals(EnumSet.noneOf(Alert.class), alerts.update(64, 0, -1, 16, 0, 10));
        assertEquals(EnumSet.noneOf(Alert.class), alerts.update(64, 1, -1, 16, 0, 10));
        assertEquals(EnumSet.of(Alert.FireCharges), alerts.update(64, 0, -1, 16, 0, 10));
        assertEquals(EnumSet.noneOf(Alert.class), alerts.update(64, 0, -1, 16, 0, 10));
        alerts.reset();
        assertEquals(EnumSet.noneOf(Alert.class), alerts.update(64, 0, -1, 16, 0, 10));
    }
}
