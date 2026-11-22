package com.example.addon.mixin;

import net.minecraft.entity.projectile.FishingBobberEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(FishingBobberEntity.class)
public interface AhoyFishingBobberAccessor {
    @Accessor("caughtFish")
    boolean tim$hasCaughtFish();
}
