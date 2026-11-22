package com.example.addon.mixin;

import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ItemStackRenderState.class)
public interface ItemRenderStateAccessor {
    @Accessor("activeLayerCount")
    int tim$getLayerCount();

    @Accessor("layers")
    ItemStackRenderState.LayerRenderState[] tim$getLayers();
}
