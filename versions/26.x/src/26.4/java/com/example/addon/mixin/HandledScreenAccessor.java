package com.example.addon.mixin;

import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import java.util.List;

@Mixin(AbstractContainerScreen.class)
public interface HandledScreenAccessor {
    @Accessor("leftPos")
    int getGuiX();

    @Accessor("topPos")
    int getGuiY();

    @Accessor("slotGroups")
    List<SlotGroup> tim$getSlotGroups();

}
