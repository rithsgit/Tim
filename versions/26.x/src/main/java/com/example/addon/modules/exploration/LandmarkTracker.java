package com.example.addon.modules.exploration;

import com.example.addon.modules.exploration.LandmarkAssistant.Kind;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import static meteordevelopment.meteorclient.MeteorClient.mc;
import java.util.HashSet;
import java.util.Set;

abstract class LandmarkTracker {
    enum RenderMode { GLOW, SPECTRAL, PULSE }
    final LandmarkAssistant owner;
    final Kind kind;
    final Setting<Boolean> override;
    private final Setting<Boolean> disconnectOnPlayer, autoDisableOnLowHealth;
    final Set<ChunkPos> visited = new HashSet<>();
    private boolean running;

    LandmarkTracker(LandmarkAssistant owner, Kind kind) {
        this.owner = owner;
        this.kind = kind;
        override = group("General").add(new BoolSetting.Builder().name(kind.id + "-override-defaults")
            .description("Use this tracker's own range, render mode, alert and safety settings.")
            .defaultValue(false).visible(this::editing).build());
        SettingGroup sgSafety = group("Safety");
        disconnectOnPlayer = sgSafety.add(new BoolSetting.Builder()
            .name(kind.id + "-disconnect-on-player")
            .description("Instantly disconnects from the server if another player enters render distance.")
            .defaultValue(false).visible(this::local).build()
        );

        autoDisableOnLowHealth = sgSafety.add(new BoolSetting.Builder()
            .name(kind.id + "-auto-disable-on-low-health")
            .description("Disables the module if health is critical.")
            .defaultValue(true).visible(this::local).build()
        );
    }

    final SettingGroup group(String name) {
        String title = kind.label + " - " + name;
        var existing = owner.settings.getGroup(title);
        return existing != null ? existing : owner.settings.createGroup(title);
    }

    final boolean editing() { return owner.editing.get() == kind; }
    final boolean local() { return editing() && override.get(); }
    final <T> T effective(Setting<T> local, Setting<T> shared) {
        return (override.get() ? local : shared).get();
    }

    final void setRunning(boolean value) {
        if (running == value) return;
        running = value;
        visited.clear();
        if (running) onActivate();
        else onDeactivate();
    }

    public final boolean isActive() { return running && owner.isActive(); }
    final void toggle() { if (owner.isActive()) owner.toggle(); }
    final void info(String message) { owner.info("LA: %s", message); }
    final void warning(String message) { owner.warning("LA: %s", message); }
    final void error(String message) { owner.error("LA: %s", message); }

    final void report(LandmarkFindings findings, BlockPos pos, String label, boolean landmark) {
        findings.add(kind, pos.getX(), pos.getY(), pos.getZ(), label, landmark);
    }

    final void entities(LandmarkFindings findings, Iterable<? extends Entity> entities, String label, boolean landmark) {
        for (Entity entity : entities) if (entity.isAlive()) report(findings, entity.blockPosition(), label, landmark);
    }

    final boolean unsafe() {
        if (performSafetyChecks()) return true;
        if (!effective(disconnectOnPlayer, owner.disconnect) || !owner.checkPlayersOnce()) return false;
        for (Player player : mc.level.players()) {
            if (player == mc.player || player.isSpectator()) continue;
            if (player.distanceTo(mc.player) < 128) {
                info("§cPlayer detected in render distance! Disconnecting...");
                mc.getConnection().getConnection().disconnect(new DisconnectionDetails(Component.literal("Player detected in render distance")));
                return true;
            }
        }
        return false;
    }

    private boolean performSafetyChecks() {
        if (!effective(autoDisableOnLowHealth, owner.lowHealth)) return false;
        boolean hasTotem = mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)
            || mc.player.getMainHandItem().is(Items.TOTEM_OF_UNDYING);
        if (hasTotem && mc.player.getHealth() <= 6) {
            error("Health is critical, disabling to prevent totem pop.");
            toggle();
            return true;
        }
        return false;
    }

    abstract int scanRange();
    abstract void scanBlock(BlockEntity be);
    abstract void collect(LandmarkFindings findings);
    abstract void onActivate();
    abstract void onDeactivate();
    abstract void onTick(TickEvent.Post event);
    abstract void onRender(Render3DEvent event);
}
