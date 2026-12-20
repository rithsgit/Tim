package com.example.addon.utils;

import meteordevelopment.meteorclient.events.meteor.KeyInputEvent;
import meteordevelopment.meteorclient.events.meteor.MouseClickEvent;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.utils.misc.input.KeyAction;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.KeyMapping;
import com.example.addon.mixin.KeyBindingAccessor;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.function.IntConsumer;

public final class MeteorCompat {
    private MeteorCompat() {}

    public static int key(KeyInputEvent event) {
        return event.key();
    }

    public static int modifiers(KeyInputEvent event) {
        return event.modifiers();
    }

    public static void listenForMouseReleases(IntConsumer action) {
        MeteorClient.EVENT_BUS.subscribe(new MouseReleaseListener(action));
    }

    private record MouseReleaseListener(IntConsumer action) {
        @EventHandler
        private void onMouse(MouseClickEvent event) {
            if (!event.isCancelled() && event.action == KeyAction.Release) action.accept(event.button());
        }
    }

    public static InputConstants.Key boundKey(KeyMapping binding) {
        return ((KeyBindingAccessor) binding).tim$getBoundKey();
    }
}
