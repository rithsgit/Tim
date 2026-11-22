package com.example.addon.mixin;

import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.item.model.special.SpecialModelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ItemRenderState.LayerRenderState.class)
public interface ItemRenderLayerAccessor {
    @Accessor("tints")
    int[] tim$getTints();

    @Accessor("specialModelType")
    SpecialModelRenderer<?> tim$getSpecialModel();
}
