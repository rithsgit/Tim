package com.example.addon.mixin;

import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(HandledScreen.class)
public interface HandledScreenAccessor {
    @Accessor("x")
    int getGuiX();

    @Accessor("y")
    int getGuiY();

    @Accessor("focusedSlot")
    Slot getFocusedSlot();

    @Invoker("getSlotAt")
    Slot tim$slotAt(double x, double y);
}