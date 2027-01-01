package com.example.addon.modules.inventory;


import com.mojang.blaze3d.platform.InputConstants;
import com.example.addon.utils.GameApi;
import com.example.addon.Tim;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.KeybindSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.misc.Keybind;
import meteordevelopment.meteorclient.utils.misc.input.Input;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.player.SlotUtils;
import meteordevelopment.orbit.EventHandler;

public class TotalDisposal extends Module {
    public enum ModifierKey {
        Control,
        Shift
    }

    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Keybind> dropKey = sgGeneral.add(new KeybindSetting.Builder()
        .name("drop-key").description("Key to drop the entire inventory, including armor and offhand.")
        .defaultValue(Keybind.none()).build());

    private final Setting<Keybind> killKey = sgGeneral.add(new KeybindSetting.Builder()
        .name("kill-key").description("Key to send the /kill command.")
        .defaultValue(Keybind.none()).build());

    private final Setting<ModifierKey> modifier = sgGeneral.add(new EnumSetting.Builder<ModifierKey>()
        .name("modifier").description("The required modifier key that must be held.")
        .defaultValue(ModifierKey.Control).build());

    private boolean wasDropPressed = false;
    private boolean wasKillPressed = false;

    public TotalDisposal() {
        super(Tim.CATEGORY, "total-disposal", "Drop items and /kill via dedicated key combinations.");
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (GameApi.screen(mc) != null) return;

        boolean dropPressed = dropKey.get().isPressed();
        boolean killPressed = killKey.get().isPressed();

        if (checkModifiers()) {
            if (dropPressed && !wasDropPressed) {
                executeDrop();
            }
            if (killPressed && !wasKillPressed) {
                executeKill();
            }
        }

        wasDropPressed = dropPressed;
        wasKillPressed = killPressed;
    }

    private boolean checkModifiers() {
        return switch (modifier.get()) {
            case Control -> Input.isKeyPressed(InputConstants.KEY_LCONTROL) || Input.isKeyPressed(InputConstants.KEY_RCONTROL);
            case Shift   -> Input.isKeyPressed(InputConstants.KEY_LSHIFT) || Input.isKeyPressed(InputConstants.KEY_RSHIFT);
        };
    }

    private void executeDrop() {
        if (mc.player == null || mc.player.containerMenu != mc.player.inventoryMenu) {
            error("Cannot drop items while another inventory is open.");
            return;
        }
        for (int i = 0; i <= SlotUtils.ARMOR_END; i++) InvUtils.drop().slot(i);
        InvUtils.drop().slotOffhand();
        info("Inventory dropped.");
    }

    private void executeKill() {
        if (mc.player != null) {
            mc.player.connection.sendCommand("kill");
            info("Sent /kill command.");
        }
    }
}