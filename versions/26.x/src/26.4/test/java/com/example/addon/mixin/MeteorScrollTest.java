package com.example.addon.mixin;

import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MeteorScrollTest {
    @Test
    void scrollRangeCollapsesOnlyWhenContentFits() throws ReflectiveOperationException {
        var handler = MeteorScrollMixin.class.getDeclaredMethod("tim$nonNegativeScrollLimit", double.class);
        assertEquals(2, handler.getAnnotation(ModifyArg.class).index());
        handler.setAccessible(true);
        var view = new MeteorScrollMixin() {};
        for (double limit : new double[] {-0.3359999999999985, -0.0, 0.0, 3.5, 100.0}) {
            double safeLimit = (double) handler.invoke(view, limit);
            assertEquals(limit <= 0 ? 0.0 : Math.min(12.0, limit), Math.clamp(12.0, 0.0, safeLimit));
        }
    }
}
