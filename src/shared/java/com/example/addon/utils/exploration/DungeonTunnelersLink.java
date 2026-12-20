package com.example.addon.utils.exploration;

import com.example.addon.modules.exploration.DungeonAssistant;
import com.example.addon.modules.exploration.Tunnelers;

import meteordevelopment.meteorclient.events.game.GameJoinedEvent;
import meteordevelopment.meteorclient.events.meteor.ActiveModulesChangedEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.orbit.EventHandler;

public final class DungeonTunnelersLink {
    interface Controller {
        boolean dungeonActive();
        boolean tunnelersActive();
        void setDungeonMode(boolean dungeon);
        void enableTunnelers();
    }

    private final Controller controller;
    private boolean dungeonActive;
    private boolean checkAfterJoin = true;

    public DungeonTunnelersLink() {
        this(new Controller() {
            public boolean dungeonActive() { return Modules.get().get(DungeonAssistant.class).isActive(); }
            public boolean tunnelersActive() { return Modules.get().get(Tunnelers.class).isActive(); }
            public void setDungeonMode(boolean dungeon) { Modules.get().get(Tunnelers.class).setDungeonMode(dungeon); }
            public void enableTunnelers() { Modules.get().get(Tunnelers.class).toggle(); }
        });
    }

    DungeonTunnelersLink(Controller controller) {
        this.controller = controller;
    }

    @EventHandler
    private void onModulesChanged(ActiveModulesChangedEvent event) {
        modulesChanged();
    }

    void modulesChanged() {
        boolean active = controller.dungeonActive();
        if (dungeonActive == active) return;
        dungeonActive = active;
        controller.setDungeonMode(active);
        if (active && !controller.tunnelersActive()) controller.enableTunnelers();
    }

    @EventHandler
    private void onGameJoined(GameJoinedEvent event) {
        joined();
    }

    void joined() {
        checkAfterJoin = true;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        tick();
    }

    void tick() {
        if (!checkAfterJoin) return;
        checkAfterJoin = false;
        if (controller.dungeonActive()) {
            dungeonActive = true;
            controller.setDungeonMode(true);
            if (!controller.tunnelersActive()) controller.enableTunnelers();
        }
    }
}
