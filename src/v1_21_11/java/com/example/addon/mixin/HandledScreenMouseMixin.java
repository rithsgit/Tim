package com.example.addon.mixin;

import com.example.addon.modules.inventory.Inventory101;
import com.example.addon.utils.HandledScreenActions;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(HandledScreen.class)
public abstract class HandledScreenMouseMixin {
    @Shadow protected Slot focusedSlot;

    @Inject(method = "mouseDragged", at = @At("HEAD"))
    private void tim$shiftDrag(Click click, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
        if (click.button() != 0) return;
        Inventory101 module = Modules.get().get(Inventory101.class);
        if (module != null && module.isActive()) module.shiftDrag(click.x(), click.y(), dx, dy);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void tim$onMouseClicked(Click click, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (click.button() == 2 && HandledScreenActions.handleMiddleClick(focusedSlot)) cir.setReturnValue(true);
    }
}
