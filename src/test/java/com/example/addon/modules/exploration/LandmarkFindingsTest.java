package com.example.addon.modules.exploration;

import com.example.addon.modules.exploration.LandmarkAssistant.Kind;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LandmarkFindingsTest {
    private final LandmarkFindings findings = new LandmarkFindings();

    @Test void focusAndHudUseNearestVisibleTargetButChestsDoNotTriggerScout() {
        findings.begin(0.5, 0.5, 0.5, true);
        findings.add(Kind.Chambers, 100, 0, 0, "Vault", true);
        findings.add(Kind.Chambers, 3, 4, 0, "Chest", false);
        findings.add(Kind.AncientCity, 0, -20, 0, "Shrieker", true);
        assertEquals(2, findings.summary(Kind.Chambers).count());
        assertEquals(25, findings.nearest().distanceSq());
        assertEquals("Chest", findings.nearest().label());
        assertEquals(Kind.AncientCity, findings.takeDiscovery().kind());
        assertNull(findings.takeDiscovery());
        findings.begin(0, 0, 0, true);
        assertNull(findings.nearest());
        assertNull(findings.summary(Kind.Chambers));
    }

    @Test void discoveriesClusterByTrackerUntilWorldReset() {
        findings.begin(0, 0, 0, false);
        findings.add(Kind.Chambers, 0, 10, 0, "Vault", true);
        assertNull(findings.takeDiscovery());
        findings.begin(0, 0, 0, true);
        findings.add(Kind.Chambers, 0, 10, 0, "Vault", true);
        assertNotNull(findings.takeDiscovery());
        findings.begin(0, 0, 0, true);
        findings.add(Kind.Chambers, 96, 20, 0, "Spawner", true);
        assertNull(findings.takeDiscovery());
        findings.add(Kind.AncientCity, 20, -45, 0, "Sensor", true);
        assertNotNull(findings.takeDiscovery());
        findings.add(Kind.Chambers, 97, 10, 0, "Vault", true);
        assertNotNull(findings.takeDiscovery());
        findings.clear();
        findings.begin(0, 0, 0, true);
        findings.add(Kind.Chambers, 0, 10, 0, "Vault", true);
        assertNotNull(findings.takeDiscovery());
    }
}
