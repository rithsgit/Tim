package com.example.addon.mixin;

import meteordevelopment.meteorclient.systems.modules.Modules;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class InactivityFpsLimiterMixinTest {
    @Test
    void startupBeforeMeteorInitializationPreservesVanillaLimit() throws ReflectiveOperationException {
        assertNull(Modules.get());
        var callback = new CallbackInfoReturnable<Integer>("getFramerateLimit", true, 120);
        var handler = InactivityFpsLimiterMixin.class.getDeclaredMethod(
            "timethrottle$unfocusedLimit", CallbackInfoReturnable.class);
        handler.setAccessible(true);
        handler.invoke(new InactivityFpsLimiterMixin(), callback);
        assertFalse(callback.isCancelled());
        assertEquals(120, callback.getReturnValueI());
    }
}
