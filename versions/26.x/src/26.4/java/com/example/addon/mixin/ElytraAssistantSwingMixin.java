package com.example.addon.mixin;

import com.example.addon.modules.movement.ElytraAssistant;
import com.example.addon.modules.movement.RocketPilot;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public class ElytraAssistantSwingMixin {
    @Inject(method = "swing", at = @At("HEAD"), cancellable = true)
    private void onSwingHand(InteractionHand hand, SwingAnimation animation, boolean force, CallbackInfoReturnable<Boolean> ci) {
        var player = Minecraft.getInstance().player;
        if ((Object) this != player) return;
        ItemStack stack = player.getItemInHand(hand);
        if (stack.is(Items.FIREWORK_ROCKET)) {
            // Check ElytraAssistant (for middle-click rockets)
            ElytraAssistant ea = Modules.get().get(ElytraAssistant.class);
            if (ea != null && ea.shouldSilentRocket()) {
                ci.setReturnValue(false);
                return;
            }

            // Check RocketPilot
            RocketPilot rp = Modules.get().get(RocketPilot.class);
            if (rp != null && rp.isActive() && rp.silentRockets.get()) {
                ci.setReturnValue(false);
            }
        }
    }
}