package com.example.addon.mixin;

import com.example.addon.modules.utility.Tweaker;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
public class TweakerHandsfreeMixin {
    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    private void tim$handsfreeUse(CallbackInfo info) {
        Tweaker tweaker = Modules.get().get(Tweaker.class);
        if (tweaker != null && tweaker.handleHandsfreeUse()) info.cancel();
    }

    @ModifyExpressionValue(method = "handleInputEvents", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;isUsingItem()Z", ordinal = 0))
    private boolean tim$handsfreeClicks(boolean using) {
        return using && !tim$handsfreeInput();
    }

    @ModifyExpressionValue(method = "handleInputEvents", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;isUsingItem()Z", ordinal = 1))
    private boolean tim$handsfreeHeldUse(boolean using) {
        return using && !tim$handsfreeInput();
    }

    @ModifyExpressionValue(method = "handleBlockBreaking", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;isUsingItem()Z", ordinal = 0))
    private boolean tim$handsfreeMining(boolean using) {
        if (!using) return false;
        Tweaker tweaker = Modules.get().get(Tweaker.class);
        return tweaker == null || !tweaker.handsfreeEating();
    }

    @Unique
    private boolean tim$handsfreeInput() {
        Tweaker tweaker = Modules.get().get(Tweaker.class);
        return tweaker != null && tweaker.handsfreeInputActive();
    }
}
