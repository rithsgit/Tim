package com.example.addon.utils;

import com.example.addon.utils.inventory.IconGlowShape;

import com.example.addon.mixin.PlayerInventoryAccessor;
import com.example.addon.mixin.ItemRenderLayerAccessor;
import com.example.addon.mixin.ItemRenderStateAccessor;
import com.example.addon.mixin.ModernItemRenderLayerAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.texture.SpriteContents;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.util.math.Direction;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.Tameable;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.InventoryS2CPacket;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;

public final class MinecraftCompat {
    private MinecraftCompat() {
    }

    public static int selectedSlot(PlayerInventory inventory) {
        return ((PlayerInventoryAccessor) (Object) inventory).tim$getSelectedSlot();
    }

    public static int inventorySyncId(InventoryS2CPacket packet) {
        return packet.syncId();
    }

    public static List<ItemStack> inventoryContents(InventoryS2CPacket packet) {
        return packet.contents();
    }

    public static boolean collectFlatIconSprites(ItemStack stack, BiConsumer<SpriteContents, Integer> consumer) {
        MinecraftClient client = MinecraftClient.getInstance();
        ItemRenderState state = new ItemRenderState();
        client.getItemModelManager().clearAndUpdate(state, stack, ItemDisplayContext.GUI, client.world, client.player, 0);
        if (state.isEmpty() || state.isSideLit()) return false;
        ItemRenderStateAccessor accessor = (ItemRenderStateAccessor) (Object) state;
        boolean found = false;
        for (int i = 0; i < accessor.tim$getLayerCount(); i++) {
            ItemRenderState.LayerRenderState layer = accessor.tim$getLayers()[i];
            ItemRenderLayerAccessor layerAccessor = (ItemRenderLayerAccessor) (Object) layer;
            if (layerAccessor.tim$getSpecialModel() != null
                || !((ModernItemRenderLayerAccessor) (Object) layer).tim$getTransform().equals(net.minecraft.client.render.model.json.Transformation.IDENTITY)) return false;
            int[] tints = layerAccessor.tim$getTints();
            boolean layerFound = false;
            for (var quad : layer.getQuads()) {
                if (!isFlatQuad(quad)) return false;
                if (quad.face() == Direction.NORTH || quad.face() == Direction.SOUTH) {
                    if (!isFullFace(quad) || !hasStandardUV(quad)) return false;
                    int index = quad.tintIndex();
                    consumer.accept(quad.sprite().getContents(), index >= 0 && index < tints.length ? tints[index] : -1);
                    layerFound = true;
                }
            }
            if (!layerFound) return false;
            found = true;
        }
        return found;
    }

    private static boolean isFlatQuad(net.minecraft.client.render.model.BakedQuad quad) {
        for (int i = 0; i < 4; i++) {
            float z = quad.getPosition(i).z();
            if (!Float.isFinite(z) || z < 0.4687F || z > 0.5313F) return false;
        }
        return true;
    }

    private static boolean isFullFace(net.minecraft.client.render.model.BakedQuad quad) {
        int corners = 0;
        for (int i = 0; i < 4; i++) {
            float x = quad.getPosition(i).x(), y = quad.getPosition(i).y();
            int cx = Math.abs(x) < 0.0001F ? 0 : Math.abs(x - 1) < 0.0001F ? 1 : -1;
            int cy = Math.abs(y) < 0.0001F ? 0 : Math.abs(y - 1) < 0.0001F ? 1 : -1;
            if (cx < 0 || cy < 0) return false;
            corners |= 1 << (cx + 2 * cy);
        }
        return corners == 15;
    }

    private static boolean hasStandardUV(net.minecraft.client.render.model.BakedQuad quad) {
        var sprite = quad.sprite();
        for (int i = 0; i < 4; i++) {
            var position = quad.getPosition(i);
            long uv = quad.getTexcoords(i);
            if (!IconGlowShape.hasStandardUV(position.x(), position.y(),
                Float.intBitsToFloat((int) (uv >>> 32)), Float.intBitsToFloat((int) uv),
                sprite.getMinU(), sprite.getMaxU(), sprite.getMinV(), sprite.getMaxV())) return false;
        }
        return true;
    }

    public static List<ItemStack> mainStacks(PlayerInventory inventory) {
        return ((PlayerInventoryAccessor) (Object) inventory).tim$getMain();
    }

    public static List<ItemStack> allPlayerStacks(PlayerEntity player) {
        List<ItemStack> stacks = new ArrayList<>(mainStacks(player.getInventory()));
        stacks.add(player.getOffHandStack());
        stacks.addAll(armorStacks(player));
        return stacks;
    }

    public static List<ItemStack> armorStacks(LivingEntity entity) {
        List<ItemStack> stacks = new ArrayList<>(4);
        for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
            stacks.add(entity.getEquippedStack(slot));
        }
        return stacks;
    }

    public static List<ItemStack> armorStacks(MobEntity mob) {
        return armorStacks((LivingEntity) mob);
    }

    public static UUID ownerUuid(MobEntity mob) {
        if (mob instanceof Tameable tameable && tameable.getOwnerReference() != null) {
            return tameable.getOwnerReference().getUuid();
        }
        return null;
    }

    public static double previousX(Entity entity) {
        return entity.lastX;
    }

    public static double previousZ(Entity entity) {
        return entity.lastZ;
    }

    public static float tickProgress(RenderTickCounter counter, boolean ignoreFreeze) {
        return counter.getTickProgress(ignoreFreeze);
    }

    public static Vec3d position(Entity entity) {
        return new Vec3d(entity.getX(), entity.getY(), entity.getZ());
    }

    public static UUID profileId(com.mojang.authlib.GameProfile profile) {
        return profile.id();
    }

    public static String profileName(com.mojang.authlib.GameProfile profile) {
        return profile.name();
    }

    public static net.minecraft.component.type.ProfileComponent profileComponent(com.mojang.authlib.GameProfile profile) {
        return net.minecraft.component.type.ProfileComponent.ofStatic(profile);
    }

    public static boolean isClient(World world) {
        return world.isClient();
    }

    public static SoundEvent itemBreakSound() {
        return SoundEvents.ENTITY_ITEM_BREAK.value();
    }
}
