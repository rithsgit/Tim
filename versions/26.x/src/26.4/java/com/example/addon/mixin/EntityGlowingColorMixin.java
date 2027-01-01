package com.example.addon.mixin;

import com.example.addon.utils.GlowingRegistry;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
public class EntityGlowingColorMixin {
    @ModifyExpressionValue(method = {"render", "submitFeatures"}, at = @At(value = "FIELD",
        target = "Lnet/minecraft/client/renderer/state/level/LevelRenderState;shouldShowEntityOutlines:Z"))
    private boolean tim$showOutlines(boolean vanilla) {
        return vanilla || !GlowingRegistry.isEmpty();
    }
}
