package com.example.addon.mixin;

import com.example.addon.utils.LandmarkProfile;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Modules.class, remap = false)
public abstract class LandmarkProfileMixin {
    @Inject(method = "fromTag", at = @At(value = "INVOKE",
        target = "Lmeteordevelopment/meteorclient/systems/modules/Modules;disableAll()V", shift = At.Shift.AFTER))
    private void tim$importLandmarks(CompoundTag root, CallbackInfoReturnable<Modules> cir) {
        LandmarkProfile.load(root);
    }
}
