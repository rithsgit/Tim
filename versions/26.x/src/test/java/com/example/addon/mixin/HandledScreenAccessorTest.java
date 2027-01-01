package com.example.addon.mixin;

import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import static org.junit.jupiter.api.Assertions.assertTrue;

class HandledScreenAccessorTest {
    @Test
    void classTargetedAccessorDeclaresOnlyMixinAccessorsOrInvokers() {
        for (var method : HandledScreenAccessor.class.getDeclaredMethods()) {
            assertTrue(method.isAnnotationPresent(Accessor.class) || method.isAnnotationPresent(Invoker.class),
                method::toString);
        }
    }
}
