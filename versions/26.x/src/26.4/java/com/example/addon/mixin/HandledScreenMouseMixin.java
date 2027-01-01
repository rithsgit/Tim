package com.example.addon.mixin;

import com.example.addon.modules.inventory.Inventory101;
import com.example.addon.utils.GameApi;
import com.example.addon.utils.HandledScreenActions;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.mojang.blaze3d.platform.InputConstants;
import org.spongepowered.asm.mixin.Mixin;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
public abstract class HandledScreenMouseMixin {
    @Inject(method = "slotClicked", at = @At("HEAD"))
    private void tim$beginShiftDrag(SlotWidget widget, int id, int button, ContainerInput action, CallbackInfo ci) {
        Slot slot = widget == null ? null : widget.slot();
        if (button != 0 || action != ContainerInput.QUICK_MOVE || slot == null || !slot.hasItem()) return;
        Inventory101 module = Modules.get().get(Inventory101.class);
        if (module != null && module.isActive()) module.beginShiftDrag((AbstractContainerScreen<?>) (Object) this, slot);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void onRenderGlobalShulkerIcons(GuiGraphicsExtractor context, CallbackInfo ci) {
        ((com.example.addon.utils.ContainerIcons) this).tim$renderIcons(context);
    }

    @Inject(method = "mouseDragged", at = @At("HEAD"))
    private void tim$shiftDrag(MouseButtonEvent click, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
        if (click.button() != InputConstants.MOUSE_BUTTON_LEFT) return;
        Inventory101 module = Modules.get().get(Inventory101.class);
        if (module != null && module.isActive()) module.shiftDrag(click.x(), click.y(), dx, dy);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void tim$onMouseClicked(MouseButtonEvent click, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (click.button() != InputConstants.MOUSE_BUTTON_MIDDLE) return;
        Slot slot = GameApi.slotAt((HandledScreenAccessor) this, click.x(), click.y());
        if (HandledScreenActions.handleMiddleClick(slot)) cir.setReturnValue(true);
    }
}
