package com.example.addon.mixin;

import com.example.addon.hud.TimmyIconHud;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MouseHandler.class, priority = 1100)
public class TimmyMouseMixin {
    @Inject(method = {"onButton", "onScroll", "onMove"}, at = @At("HEAD"))
    private void tim$recordInput(CallbackInfo ci) {
        TimmyIconHud.recordUserInput();
    }
}
