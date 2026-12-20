package com.example.addon.utils.exploration;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DungeonTunnelersLinkTest {
    private static final class Modules implements DungeonTunnelersLink.Controller {
        boolean dungeon;
        boolean tunnelers;
        boolean dungeonMode;
        int enables;
        DungeonTunnelersLink link;

        public boolean dungeonActive() { return dungeon; }
        public boolean tunnelersActive() { return tunnelers; }
        public void setDungeonMode(boolean value) { dungeonMode = value; }
        public void enableTunnelers() {
            tunnelers = true;
            enables++;
            link.modulesChanged();
        }
    }

    @Test
    void enablesTunnelersAndReturnsItToDefaultWithoutDisablingIt() {
        Modules modules = new Modules();
        modules.link = new DungeonTunnelersLink(modules);
        modules.dungeon = true;
        modules.link.modulesChanged();
        assertTrue(modules.tunnelers);
        assertTrue(modules.dungeonMode);
        assertEquals(1, modules.enables);

        modules.dungeon = false;
        modules.link.modulesChanged();
        assertTrue(modules.tunnelers);
        assertFalse(modules.dungeonMode);
        assertEquals(1, modules.enables);
    }

    @Test
    void switchesAlreadyEnabledTunnelersAndAllowsLaterManualChanges() {
        Modules modules = new Modules();
        modules.tunnelers = true;
        modules.link = new DungeonTunnelersLink(modules);
        modules.dungeon = true;
        modules.link.modulesChanged();
        assertTrue(modules.dungeonMode);
        assertEquals(0, modules.enables);

        modules.dungeonMode = false;
        modules.link.modulesChanged();
        assertFalse(modules.dungeonMode);
    }

    @Test
    void restoresLinkOnFirstTickAfterWorldJoin() {
        Modules modules = new Modules();
        modules.link = new DungeonTunnelersLink(modules);
        modules.dungeon = true;
        modules.link.modulesChanged();
        modules.tunnelers = false;
        modules.dungeonMode = false;

        modules.link.joined();
        assertFalse(modules.tunnelers);
        modules.link.tick();
        assertTrue(modules.tunnelers);
        assertTrue(modules.dungeonMode);
        assertEquals(2, modules.enables);

        modules.tunnelers = false;
        modules.link.tick();
        assertFalse(modules.tunnelers);
    }

    @Test
    void joiningWithoutDungeonAssistantDoesNotChangeTunnelers() {
        Modules modules = new Modules();
        modules.tunnelers = true;
        modules.dungeonMode = true;
        modules.link = new DungeonTunnelersLink(modules);
        modules.link.joined();
        modules.link.tick();
        assertTrue(modules.dungeonMode);
        assertTrue(modules.tunnelers);
    }
}
