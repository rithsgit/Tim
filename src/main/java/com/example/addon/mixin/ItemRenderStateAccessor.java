package com.example.addon.mixin;

import net.minecraft.client.render.item.ItemRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ItemRenderState.class)
public interface ItemRenderStateAccessor {
    @Accessor("layerCount")
    int tim$getLayerCount();

    @Accessor("layers")
    ItemRenderState.LayerRenderState[] tim$getLayers();
}
