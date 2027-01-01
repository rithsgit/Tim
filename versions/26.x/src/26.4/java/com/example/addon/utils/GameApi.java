package com.example.addon.utils;

import com.example.addon.mixin.HandledScreenAccessor;
import net.minecraft.world.inventory.Slot;
import com.mojang.blaze3d.platform.InputConstants;
import meteordevelopment.meteorclient.renderer.text.TextRenderer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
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
import net.minecraft.world.entity.monster.Enderman;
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
import com.example.addon.mixin.ItemRenderLayerAccessor;
import net.minecraft.core.Holder;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.entity.SignTextSlot;
import org.lwjgl.sdl.SDLKeyboard;
import org.lwjgl.sdl.SDLMouse;

import java.util.List;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

public final class GameApi {
    private GameApi() {}

    public static Slot slotAt(HandledScreenAccessor screen, double x, double y) {
        for (var group : screen.tim$getSlotGroups()) {
            for (var widget : group.children()) {
                if (widget.isActive() && widget.isMouseOver(x, y)) return widget.slot();
            }
        }
        return null;
    }

    public static final InputConstants.Type KEYBOARD = InputConstants.Type.KEYBOARD;

    private static boolean keyDown(int key) {
        return InputConstants.isKeyDown(key);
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
            && (SDLMouse.nSDL_GetMouseState(0, 0) & (1 << (key.getValue() - 1))) != 0;
    }

    public static boolean anyInput() {
        var keys = SDLKeyboard.SDL_GetKeyboardState();
        for (int i = 0; keys != null && i < keys.limit(); i++) {
            if (keys.get(i) != 0) return true;
        }
        return SDLMouse.nSDL_GetMouseState(0, 0) != 0;
    }

    public static Screen screen(Minecraft mc) { return mc.gui.screen(); }
    public static void setScreen(Minecraft mc, Screen screen) { mc.gui.setScreen(screen); }
    public static Hud hud(Minecraft mc) { return mc.gui.hud; }
    public static ChatComponent chat(Minecraft mc) { return hud(mc).getChat(); }
    public static Camera camera(Minecraft mc) { return mc.gameRenderer.mainCamera(); }
    public static int sectionCount(Minecraft mc) { return mc.levelRenderer.visibleSections().size(); }
    public static boolean swinging(LocalPlayer player) { return player.isSwinging(); }
    public static boolean creepy(Entity entity) { return entity instanceof Enderman mob && mob.isCreepy(); }
    public static Block copper() { return Blocks.COPPER_BLOCK.weathering().unaffected(); }
    public static SoundEvent challengeSound() { return SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(); }
    public static Stream<ItemStack> copies(BundleContents bundle) { return bundle.itemCopies(); }
    public static BlockHitResult hit(ServerboundUseItemOnPacket packet) { return packet.hitResult(); }
    public static int playerId(ClientboundTakeItemEntityPacket packet) { return packet.playerId(); }
    public static int itemId(ClientboundTakeItemEntityPacket packet) { return packet.itemId(); }
    public static int amount(ClientboundTakeItemEntityPacket packet) { return packet.amount(); }

    public static void swing(LocalPlayer player, InteractionHand hand) {
        player.swing(hand, SwingAnimation.DEFAULT, false);
    }

    public static void rebuild(Minecraft mc) {
        mc.levelRenderer.invalidateCompiledGeometry(mc.level, mc.options, camera(mc), mc.getBlockColors());
    }

    public static boolean falling(FluidState fluid) {
        return fluid.isFalling();
    }

    public static SimpleSoundInstance sound(SoundEvent event, float pitch, float volume) {
        return SimpleSoundInstance.forUI(Holder.direct(event), pitch, volume);
    }

    public static void playPlacement(Minecraft mc, BlockItem item, BlockPos pos) {
        var sound = item.getBlock().defaultBlockState().getSounds(mc.level);
        sound.placeSound().ifPresent(event -> mc.level.playSound(null, pos, event.value(), SoundSource.BLOCKS,
            (sound.volume() + 1.0f) / 2, sound.pitch() * 0.8f));
    }

    public static SignText[] signText(SignBlockEntity sign) {
        return new SignText[] { sign.getText(SignTextSlot.FRONT), sign.getText(SignTextSlot.BACK) };
    }

    public static ServerboundSignUpdatePacket signUpdate(BlockPos pos, String[] rows) {
        return new ServerboundSignUpdatePacket(pos, List.of(rows), SignTextSlot.FRONT);
    }

    public static SignText editSign(SignText text, UnaryOperator<Component> edit) {
        return text.asMutable().modifyLines(edit).asImmutable();
    }

    public static void visit(Component text, FormattedText.StyledContentConsumer<net.minecraft.util.Unit> visitor) {
        text.visitWithoutResult(visitor, Style.EMPTY);
    }

    public static void beginText(TextRenderer renderer, GuiGraphicsExtractor graphics) {
        renderer.begin(graphics, 1.0, false, true);
    }

    public static List<BakedQuad> quads(ItemStackRenderState.LayerRenderState layer) {
        return ((ItemRenderLayerAccessor) layer).tim$getQuads().all();
    }

    public static int dyeColor(DyeColor color) {
        return switch (color) {
            case WHITE -> 0xf9fffe;
            case ORANGE -> 0xf9801d;
            case MAGENTA -> 0xc74ebd;
            case LIGHT_BLUE -> 0x3ab3da;
            case YELLOW -> 0xfed83d;
            case LIME -> 0x80c71f;
            case PINK -> 0xf38baa;
            case GRAY -> 0x474f52;
            case LIGHT_GRAY -> 0x9d9d97;
            case CYAN -> 0x169c9c;
            case PURPLE -> 0x8932b8;
            case BLUE -> 0x3c44aa;
            case BROWN -> 0x835432;
            case GREEN -> 0x5e7c16;
            case RED -> 0xb02e26;
            case BLACK -> 0x1d1d21;
        };
    }
}
