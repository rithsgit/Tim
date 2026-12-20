package com.example.addon.utils;

import meteordevelopment.meteorclient.events.meteor.KeyEvent;
import meteordevelopment.meteorclient.events.meteor.MouseClickEvent;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.utils.misc.input.KeyAction;
import meteordevelopment.orbit.EventHandler;
import com.example.addon.mixin.KeyBindingAccessor;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import java.util.function.IntConsumer;

public final class MeteorCompat {
    private MeteorCompat() {}

    public static int key(KeyEvent event) {
        return event.key();
    }

    public static int modifiers(KeyEvent event) {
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

    public static InputUtil.Key boundKey(KeyBinding binding) {
        return ((KeyBindingAccessor) binding).tim$getBoundKey();
    }
}
