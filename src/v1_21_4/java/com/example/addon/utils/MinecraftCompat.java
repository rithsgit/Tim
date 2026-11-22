package com.example.addon.utils;

import com.example.addon.utils.inventory.IconGlowShape;

import com.example.addon.mixin.PlayerInventoryAccessor;
import com.example.addon.mixin.ItemRenderLayerAccessor;
import com.example.addon.mixin.ItemRenderStateAccessor;
import com.example.addon.mixin.LegacyItemRenderLayerAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.texture.SpriteContents;
import net.minecraft.item.ModelTransformationMode;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.InventoryS2CPacket;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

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
        return packet.getSyncId();
    }

    public static List<ItemStack> inventoryContents(InventoryS2CPacket packet) {
        return packet.getContents();
    }

    public static boolean collectFlatIconSprites(ItemStack stack, BiConsumer<SpriteContents, Integer> consumer) {
        MinecraftClient client = MinecraftClient.getInstance();
        ItemRenderState state = new ItemRenderState();
        client.getItemModelManager().update(state, stack, ModelTransformationMode.GUI, client.world, client.player, 0);
        if (state.isEmpty() || state.hasDepth() || state.isSideLit()) return false;
        ItemRenderStateAccessor accessor = (ItemRenderStateAccessor) (Object) state;
        boolean found = false;
        for (int i = 0; i < accessor.tim$getLayerCount(); i++) {
            ItemRenderState.LayerRenderState layer = accessor.tim$getLayers()[i];
            var model = ((LegacyItemRenderLayerAccessor) (Object) layer).tim$getModel();
            ItemRenderLayerAccessor layerAccessor = (ItemRenderLayerAccessor) (Object) layer;
            if (model == null || layerAccessor.tim$getSpecialModel() != null
                || !model.getTransformation().gui().equals(net.minecraft.client.render.model.json.Transformation.IDENTITY)) return false;
            int[] tints = layerAccessor.tim$getTints();
            boolean layerFound = false;
            for (int face = -1; face < Direction.values().length; face++) {
                Direction direction = face < 0 ? null : Direction.values()[face];
                for (var quad : model.getQuads(null, direction, Random.create(0))) {
                    if (!IconGlowShape.isFlatQuad(quad.getVertexData())) return false;
                    if (quad.getFace() == Direction.NORTH || quad.getFace() == Direction.SOUTH) {
                        if (!IconGlowShape.isFullFace(quad.getVertexData())) return false;
                        var sprite = quad.getSprite();
                        if (!IconGlowShape.hasStandardUV(quad.getVertexData(), sprite.getMinU(), sprite.getMaxU(), sprite.getMinV(), sprite.getMaxV())) return false;
                        int index = quad.getTintIndex();
                        consumer.accept(quad.getSprite().getContents(), index >= 0 && index < tints.length ? tints[index] : -1);
                        layerFound = true;
                    }
                }
            }
            if (!layerFound) return false;
            found = true;
        }
        return found;
    }

    public static List<ItemStack> mainStacks(PlayerInventory inventory) {
        return ((PlayerInventoryAccessor) (Object) inventory).tim$getMain();
    }

    public static List<ItemStack> allPlayerStacks(PlayerEntity player) {
        List<ItemStack> stacks = new ArrayList<>(mainStacks(player.getInventory()));
        stacks.add(player.getOffHandStack());
        player.getArmorItems().forEach(stacks::add);
        return stacks;
    }

    public static List<ItemStack> armorStacks(MobEntity mob) {
        List<ItemStack> stacks = new ArrayList<>();
        mob.getArmorItems().forEach(stacks::add);
        return stacks;
    }

    public static UUID ownerUuid(MobEntity mob) {
        if (mob instanceof TameableEntity tameable && tameable.getOwnerUuid() != null) {
            return tameable.getOwnerUuid();
        }
        if (mob instanceof AbstractHorseEntity horse) {
            return horse.getOwnerUuid();
        }
        return null;
    }

    public static double previousX(Entity entity) {
        return entity.prevX;
    }

    public static double previousZ(Entity entity) {
        return entity.prevZ;
    }

    public static float tickProgress(RenderTickCounter counter, boolean ignoreFreeze) {
        return counter.getTickDelta(ignoreFreeze);
    }

    public static Vec3d position(Entity entity) {
        return entity.getPos();
    }

    public static java.util.UUID profileId(com.mojang.authlib.GameProfile profile) {
        return profile.getId();
    }

    public static String profileName(com.mojang.authlib.GameProfile profile) {
        return profile.getName();
    }

    public static net.minecraft.component.type.ProfileComponent profileComponent(com.mojang.authlib.GameProfile profile) {
        return new net.minecraft.component.type.ProfileComponent(profile);
    }

    public static boolean isClient(net.minecraft.world.World world) {
        return world.isClient;
    }

    public static Vec3d cameraPosition(net.minecraft.client.render.Camera camera) {
        return camera.getPos();
    }

    public static SoundEvent itemBreakSound() {
        return SoundEvents.ENTITY_ITEM_BREAK;
    }
}
