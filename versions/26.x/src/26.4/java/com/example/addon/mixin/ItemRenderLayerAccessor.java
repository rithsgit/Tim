package com.example.addon.mixin;

import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ItemStackRenderState.LayerRenderState.class)
public interface ItemRenderLayerAccessor {
    @Accessor("quads")
    net.minecraft.client.resources.model.geometry.ItemQuads tim$getQuads();

    @Accessor("specialRenderer")
    SpecialModelRenderer<?> tim$getSpecialRenderer();

    @Accessor("itemTransform")
    ItemTransform tim$getTransform();

    @Accessor("localTransform")
    Matrix4f tim$getLocalTransform();
}
