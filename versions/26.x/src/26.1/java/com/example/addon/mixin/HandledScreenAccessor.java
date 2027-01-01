package com.example.addon.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractContainerScreen.class)
public interface HandledScreenAccessor {
    @Accessor("leftPos")
    int getGuiX();

    @Accessor("topPos")
    int getGuiY();

    @Accessor("hoveredSlot")
    Slot getFocusedSlot();

    @Invoker("getHoveredSlot")
    Slot tim$slotAt(double x, double y);
}