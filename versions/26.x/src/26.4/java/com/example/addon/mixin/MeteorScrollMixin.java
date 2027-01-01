package com.example.addon.mixin;

import meteordevelopment.meteorclient.gui.widgets.containers.WView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = WView.class, remap = false)
public abstract class MeteorScrollMixin {
    // Fractional GUI scaling can leave content slightly shorter than its viewport.
    @ModifyArg(
        method = {"onCalculateWidgetPositions", "onMouseMoved", "onMouseScrolled", "updateScroll"},
        at = @At(value = "INVOKE", target = "Ljava/lang/Math;clamp(DDD)D"),
        index = 2,
        require = 0
    )
    private double tim$nonNegativeScrollLimit(double maximum) {
        return Math.max(0.0, maximum);
    }
}
