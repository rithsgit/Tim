package com.example.addon.utils;

import com.example.addon.mixin.HandledScreenAccessor;
import net.minecraft.world.inventory.Slot;
import com.mojang.blaze3d.platform.InputConstants;
import meteordevelopment.meteorclient.renderer.text.TextRenderer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.network.protocol.game.ServerboundSignUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

public final class GameApi {
    private GameApi() {}

    public static Slot slotAt(HandledScreenAccessor screen, double x, double y) {
        return screen.tim$slotAt(x, y);
    }

    public static final InputConstants.Type KEYBOARD = InputConstants.Type.KEYSYM;

    private static boolean keyDown(int key) {
        return InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), key);
    }

    public static boolean shiftDown() {
        return keyDown(InputConstants.KEY_LSHIFT) || keyDown(InputConstants.KEY_RSHIFT);
    }

    public static boolean controlDown() {
        return keyDown(InputConstants.KEY_LCONTROL) || keyDown(InputConstants.KEY_RCONTROL);
    }

    public static boolean altDown() {
        return keyDown(InputConstants.KEY_LALT) || keyDown(InputConstants.KEY_RALT);
    }

    public static boolean pressed(InputConstants.Key key) {
        if (key.equals(InputConstants.UNKNOWN)) return false;
        if (key.getType() == KEYBOARD) return keyDown(key.getValue());
        return key.getType() == InputConstants.Type.MOUSE
            && GLFW.glfwGetMouseButton(Minecraft.getInstance().getWindow().handle(), key.getValue()) == GLFW.GLFW_PRESS;
    }

    public static boolean anyInput() {
        long window = Minecraft.getInstance().getWindow().handle();
        for (int key = GLFW.GLFW_KEY_SPACE; key <= GLFW.GLFW_KEY_LAST; key++) {
            if (isValidKey(key) && GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS) return true;
        }
        for (int button = 0; button <= GLFW.GLFW_MOUSE_BUTTON_LAST; button++) {
            if (GLFW.glfwGetMouseButton(window, button) == GLFW.GLFW_PRESS) return true;
        }
        return false;
    }

    private static boolean isValidKey(int key) {
        return key == 32 || key == 39 || key >= 44 && key <= 57 || key == 59 || key == 61
            || key >= 65 && key <= 93 || key == 96 || key >= 161 && key <= 162
            || key >= 256 && key <= 269 || key >= 280 && key <= 284
            || key >= 290 && key <= 314 || key >= 320 && key <= 336 || key >= 340 && key <= 348;
    }

    public static Screen screen(Minecraft mc) { return mc.screen; }
    public static void setScreen(Minecraft mc, Screen screen) { mc.setScreen(screen); }
    public static Gui hud(Minecraft mc) { return mc.gui; }
    public static ChatComponent chat(Minecraft mc) { return hud(mc).getChat(); }
    public static Camera camera(Minecraft mc) { return mc.gameRenderer.getMainCamera(); }
    public static int sectionCount(Minecraft mc) { return mc.levelRenderer.countRenderedSections(); }
    public static boolean swinging(LocalPlayer player) { return player.swingTime > 0; }
    public static boolean creepy(Entity entity) { return entity instanceof EnderMan mob && mob.isCreepy(); }
    public static Block copper() { return Blocks.COPPER_BLOCK; }
    public static SoundEvent challengeSound() { return SoundEvents.UI_TOAST_CHALLENGE_COMPLETE; }
    public static Stream<ItemStack> copies(BundleContents bundle) { return bundle.itemCopyStream(); }
    public static BlockHitResult hit(ServerboundUseItemOnPacket packet) { return packet.getHitResult(); }
    public static int playerId(ClientboundTakeItemEntityPacket packet) { return packet.getPlayerId(); }
    public static int itemId(ClientboundTakeItemEntityPacket packet) { return packet.getItemId(); }
    public static int amount(ClientboundTakeItemEntityPacket packet) { return packet.getAmount(); }

    public static void swing(LocalPlayer player, InteractionHand hand) {
        player.swing(hand);
    }

    public static void rebuild(Minecraft mc) {
        mc.levelRenderer.allChanged();
    }

    public static boolean falling(FluidState fluid) {
        return fluid.hasProperty(BlockStateProperties.FALLING) && fluid.getValue(BlockStateProperties.FALLING);
    }

    public static SimpleSoundInstance sound(SoundEvent event, float pitch, float volume) {
        return SimpleSoundInstance.forUI(event, pitch, volume);
    }

    public static void playPlacement(Minecraft mc, BlockItem item, BlockPos pos) {
        var sound = item.getBlock().defaultBlockState().getSoundType();
        mc.level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS,
            (sound.getVolume() + 1.0f) / 2, sound.getPitch() * 0.8f);
    }

    public static SignText[] signText(SignBlockEntity sign) {
        return new SignText[] { sign.getFrontText(), sign.getBackText() };
    }

    public static ServerboundSignUpdatePacket signUpdate(BlockPos pos, String[] rows) {
        return new ServerboundSignUpdatePacket(pos, true, rows[0], rows[1], rows[2], rows[3]);
    }

    public static SignText editSign(SignText text, UnaryOperator<Component> edit) {
        for (int i = 0; i < 4; i++) text = text.setMessage(i, edit.apply(text.getMessage(i, false)));
        return text;
    }

    public static void visit(Component text, FormattedText.StyledContentConsumer<net.minecraft.util.Unit> visitor) {
        text.visit(visitor, Style.EMPTY);
    }

    public static void beginText(TextRenderer renderer, GuiGraphicsExtractor graphics) {
        renderer.begin(1.0, false, true);
    }

    public static List<BakedQuad> quads(ItemStackRenderState.LayerRenderState layer) {
        return layer.prepareQuadList();
    }

    public static int dyeColor(DyeColor color) {
        return color.getTextureDiffuseColor();
    }
}
