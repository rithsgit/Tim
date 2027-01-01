package com.example.addon.mixin;

import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(FishingHook.class)
public interface AhoyFishingBobberAccessor {
    @Accessor("biting")
    boolean tim$hasCaughtFish();
}
