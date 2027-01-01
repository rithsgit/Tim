package com.example.addon;

import com.example.addon.modules.exploration.InspectorGadget;
import com.example.addon.modules.exploration.PortalMaker;
import com.example.addon.modules.movement.RocketPilot;
import com.example.addon.modules.utility.ServerHealthcareSystem;
import com.example.addon.modules.utility.Tweaker;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;

class OptionalBaritoneTest {
    @Test
    void moduleDiscoveryDoesNotRequireBaritone() {
        assertThrows(ClassNotFoundException.class, () -> Class.forName("baritone.api.BaritoneAPI"));
        for (Class<?> module : List.of(Tim.class, InspectorGadget.class, PortalMaker.class,
            RocketPilot.class, ServerHealthcareSystem.class, Tweaker.class)) {
            module.getDeclaredMethods();
            module.getDeclaredFields();
        }
    }
}
