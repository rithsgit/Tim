package com.example.addon.modules.exploration;

import com.example.addon.utils.GameTypes;
import com.example.addon.utils.GameApi;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.example.addon.modules.exploration.LandmarkAssistant.Kind;
import static meteordevelopment.meteorclient.MeteorClient.mc;
import com.example.addon.utils.StorageHighlights;
import com.example.addon.hud.EndAssistantHud;
import com.example.addon.utils.GlowingRegistry;

import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.ItemListSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.utils.player.Rotations;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class EndCityAssistant extends LandmarkTracker {

    // End Assistant Constants
    private static final int INTERACT_TIMEOUT_TICKS = 20;

    // End Assistant Enums
    public enum TargetType {
        CONTAINER
    }

    public enum AlertSound {
        ENDER_DRAGON_GROWL("Dragon Growl"),
        SHULKER_TELEPORT("Shulker Teleport"),
        LEVEL_UP("Level Up"),
        EXPERIENCE_ORB("Experience Orb"),
        BELL("Bell");

        private final String displayName;
        AlertSound(String displayName) { this.displayName = displayName; }
        @Override public String toString() { return displayName; }
    }

    // End Assistant State
    private final Map<BlockPos, TargetType> targets = new ConcurrentHashMap<>();
    private final Set<BlockPos> checkedContainers = new HashSet<>();
    private final Set<Integer> notifiedShulkers = new HashSet<>();
    private final Set<Integer> notifiedElytras = new HashSet<>();
    private int levitationWarnTimer = 0;
    private int totalElytrasFound = 0;
    private boolean wasAutoOpened = false;
    private int interactTimeoutTimer = 0;
    private int drinkTimer = 0;
    private int previousDrinkSlot = -1;
    private boolean hasAlertedForCurrentScreen = false;
    private final List<ItemFrame> elytraFrameTargets = new ArrayList<>();
    private final List<Shulker> shulkerTargets = new ArrayList<>();
    private final List<ShulkerBullet> bulletTargets = new ArrayList<>();

    // ── Setting Groups ─────────────────────────────────────────────
    private final SettingGroup sgGeneral      = group("General");
    private final SettingGroup sgRender       = group("Render");
    private final SettingGroup sgCity       = group("City");
    private final SettingGroup sgBlocks     = group("Targets");
    private final SettingGroup sgEntities   = group("Entities");
    private final SettingGroup sgAutomation = group("Automation");

    // ── General ────────────────────────────────────────────────────
    private final Setting<Integer> range = sgGeneral.add(new IntSetting.Builder()
        .name(kind.id + "-range").description("Detection range in chunks for all features.").defaultValue(16).min(1).max(128).sliderMin(1).sliderMax(64).visible(this::local).build());

    private final Setting<RenderMode> renderMode = sgRender.add(new EnumSetting.Builder<RenderMode>()
        .name(kind.id + "-render-mode").description("GLOW = layered bloom boxes. SPECTRAL = outline shader. PULSE = fading highlight.").defaultValue(RenderMode.GLOW).visible(this::local).build());

    private final Setting<Integer> glowLayers = sgRender.add(new IntSetting.Builder()
        .name(kind.id + "-glow-layers").description("Number of bloom layers rendered around each target.")
        .defaultValue(4).min(1).sliderMax(8)
        .visible(() -> editing() && (effective(renderMode, owner.render) == RenderMode.GLOW || effective(renderMode, owner.render) == RenderMode.PULSE))
        .build()
    );

    private final Setting<Double> glowSpread = sgRender.add(new DoubleSetting.Builder()
        .name(kind.id + "-glow-spread").description("How far each bloom layer expands outward (in blocks).")
        .defaultValue(0.04).min(0.01).sliderMax(0.15)
        .visible(() -> editing() && (effective(renderMode, owner.render) == RenderMode.GLOW || effective(renderMode, owner.render) == RenderMode.PULSE))
        .build()
    );

    private final Setting<Integer> glowBaseAlpha = sgRender.add(new IntSetting.Builder()
        .name(kind.id + "-glow-base-alpha").description("Alpha of the innermost glow layer (0-255).")
        .defaultValue(60).min(10).sliderMax(150)
        .visible(() -> editing() && (effective(renderMode, owner.render) == RenderMode.GLOW))
        .build()
    );

    private final Setting<Integer> spectralFillAlpha = sgRender.add(new IntSetting.Builder()
        .name(kind.id + "-spectral-fill-alpha")
        .description("Fill alpha for block targets in SPECTRAL mode (0 = invisible, 30 = subtle).")
        .defaultValue(30).min(0).max(120).sliderMax(80)
        .visible(() -> editing() && (effective(renderMode, owner.render) == RenderMode.SPECTRAL))
        .build()
    );

    private final Setting<Double> pulseSpeed = sgRender.add(new DoubleSetting.Builder()
        .name(kind.id + "-pulse-speed")
        .description("Pulse cycle speed. 1.0 = one full fade in/out per second.")
        .defaultValue(1.0).min(0.1).max(5.0).sliderMax(3.0)
        .visible(() -> editing() && (effective(renderMode, owner.render) == RenderMode.PULSE)).build()
    );

    private final Setting<Integer> pulseMinAlpha = sgRender.add(new IntSetting.Builder()
        .name(kind.id + "-pulse-min-alpha")
        .description("Lowest alpha reached during the pulse (0 = invisible).")
        .defaultValue(15).min(0).max(255).sliderMax(100)
        .visible(() -> editing() && (effective(renderMode, owner.render) == RenderMode.PULSE)).build()
    );

    private final Setting<Integer> pulseMaxAlpha = sgRender.add(new IntSetting.Builder()
        .name(kind.id + "-pulse-max-alpha")
        .description("Peak alpha reached during the pulse.")
        .defaultValue(220).min(15).max(255).sliderMax(255)
        .visible(() -> editing() && (effective(renderMode, owner.render) == RenderMode.PULSE)).build()
    );

    // ═══════════════════════════════════════════════════════════════
    // End Assistant Settings
    // ═══════════════════════════════════════════════════════════════

    private final Setting<Integer> cityYLevel = sgCity.add(new IntSetting.Builder()
        .name(kind.id + "-city-y-level")
        .description("Minimum Y level to scan. End Cities generate above Y = 0.")
        .defaultValue(0).min(-64).max(320).sliderMin(-64).sliderMax(320)

        .onChanged(v -> {
            visited.clear();
            targets.entrySet().removeIf(entry -> entry.getKey().getY() < v);
        })
        .visible(this::editing).build()
    );

    // EA Blocks
    private final Setting<Boolean> trackContainers = sgBlocks.add(new BoolSetting.Builder()
        .name(kind.id + "-track-chests").description("Highlight standard chests and copper chests.").defaultValue(true)
        .visible(this::editing).build()
    );

    private final Setting<SettingColor> containerColor = sgBlocks.add(new ColorSetting.Builder()
        .name(kind.id + "-chest-color").description("Color for standard chests.")
        .defaultValue(new SettingColor(255, 215, 0, 255))
        .visible(() -> editing() && (trackContainers.get())).build()
    );

    private final Setting<List<Item>> containerWhitelist = sgBlocks.add(new ItemListSetting.Builder()
        .name(kind.id + "-chest-whitelist")
        .description("Items to alert you about when opening Chests.")
        .defaultValue(List.of(
            Items.NETHERITE_BLOCK, Items.NETHERITE_INGOT, Items.DIAMOND,
            Items.DIAMOND_SWORD, Items.DIAMOND_PICKAXE, Items.DIAMOND_AXE, Items.DIAMOND_SHOVEL, Items.DIAMOND_HOE,
            Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS,
            Items.ENDER_CHEST, Items.ENCHANTED_GOLDEN_APPLE, Items.ELYTRA,
            Items.NETHERITE_SWORD, Items.NETHERITE_PICKAXE, Items.NETHERITE_AXE, Items.NETHERITE_SHOVEL, Items.NETHERITE_HOE,
            Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS,
            Items.SHULKER_BOX, GameTypes.WHITE_SHULKER_BOX, GameTypes.ORANGE_SHULKER_BOX, GameTypes.MAGENTA_SHULKER_BOX,
            GameTypes.LIGHT_BLUE_SHULKER_BOX, GameTypes.YELLOW_SHULKER_BOX, GameTypes.LIME_SHULKER_BOX, GameTypes.PINK_SHULKER_BOX,
            GameTypes.GRAY_SHULKER_BOX, GameTypes.LIGHT_GRAY_SHULKER_BOX, GameTypes.CYAN_SHULKER_BOX, GameTypes.PURPLE_SHULKER_BOX,
            GameTypes.BLUE_SHULKER_BOX, GameTypes.BROWN_SHULKER_BOX, GameTypes.GREEN_SHULKER_BOX, GameTypes.RED_SHULKER_BOX,
            GameTypes.BLACK_SHULKER_BOX,
            Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE,
            Items.SHAPER_ARMOR_TRIM_SMITHING_TEMPLATE,
            Items.SHULKER_SHELL, Items.DRAGON_BREATH, Items.END_CRYSTAL, Items.CHORUS_FRUIT
        ))
        .visible(this::editing).build()
    );

    // EA Entities
    private final Setting<Boolean> trackElytras = sgEntities.add(new BoolSetting.Builder()
        .name(kind.id + "-elytra-frames").description("Highlights Item Frames holding an Elytra.").defaultValue(true)
        .visible(this::editing).build()
    );

    private final Setting<SettingColor> elytraColor = sgEntities.add(new ColorSetting.Builder()
        .name(kind.id + "-elytra-color").description("Color for Elytra Item Frames.")
        .defaultValue(new SettingColor(255, 255, 0, 255))
        .visible(() -> editing() && (trackElytras.get())).build()
    );

    private final Setting<Boolean> trackShulkers = sgEntities.add(new BoolSetting.Builder()
        .name(kind.id + "-shulkers").description("Highlights Shulkers and Shulker Bullets.").defaultValue(true)
        .visible(this::editing).build()
    );

    private final Setting<SettingColor> shulkerColor = sgEntities.add(new ColorSetting.Builder()
        .name(kind.id + "-shulker-color").description("Color for Shulkers and Shulker Bullets.")
        .defaultValue(new SettingColor(255, 0, 255, 255))
        .visible(() -> editing() && (trackShulkers.get())).build()
    );

    // Alerts and automation
    private final Setting<Boolean> enableAlerts = group("Alerts").add(new BoolSetting.Builder()
        .name(kind.id + "-alerts")
        .description("Master toggle for audio cues and loot announcements.")
        .defaultValue(true)
        .visible(this::local).build()
    );

    private final Setting<AlertSound> alertSound = group("Alerts").add(new EnumSetting.Builder<AlertSound>()
        .name(kind.id + "-alert-sound")
        .description("Which sound to play for module alerts.")
        .defaultValue(AlertSound.ENDER_DRAGON_GROWL)
        .visible(() -> local() && (effective(enableAlerts, owner.alerts)))
        .build()
    );

    private final Setting<Double> alertVolume = group("Alerts").add(new DoubleSetting.Builder()
        .name(kind.id + "-alert-volume")
        .description("Volume of the alert sound. Goes up to 5.0 for extra loud alerts.")
        .defaultValue(1.0).min(0).max(5.0).sliderMax(5.0)
        .visible(() -> local() && (effective(enableAlerts, owner.alerts)))
        .build()
    );

    private final Setting<Boolean> autoOpenChests = sgAutomation.add(new BoolSetting.Builder()
        .name(kind.id + "-auto-open-chests")
        .description("Automatically opens nearby chests.")
        .defaultValue(false)
        .visible(this::editing).build()
    );

    private final Setting<Boolean> autoMilkLevitation = sgAutomation.add(new BoolSetting.Builder()
        .name(kind.id + "-auto-milk-levitation")
        .description("Automatically drinks milk to clear the Levitation effect.")
        .defaultValue(false)
        .visible(this::editing).build()
    );

    EndCityAssistant(LandmarkAssistant owner) { super(owner, Kind.EndCity); }

    // ── Lifecycle ───────────────────────────────────────────────────────
    @Override
    public void onActivate() {
        targets.clear();
        visited.clear();
        checkedContainers.clear();
        wasAutoOpened = false;
        interactTimeoutTimer = 0;
        notifiedShulkers.clear();
        notifiedElytras.clear();
        levitationWarnTimer = 0;
        totalElytrasFound = 0;
        drinkTimer = 0;
        previousDrinkSlot = -1;
        hasAlertedForCurrentScreen = false;
        GlowingRegistry.clear(EndCityAssistant.class);
    }

    @Override
    public void onDeactivate() {
        if (drinkTimer > 0) {
            mc.options.keyUse.setDown(false);
            if (previousDrinkSlot != -1 && mc.player != null) {
                mc.player.getInventory().setSelectedSlot(previousDrinkSlot);
            }
        }
        GlowingRegistry.clear(EndCityAssistant.class);
        targets.clear();
    }

    // ── Event Handlers ─────────────────────────────────────────────
    @Override
    void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) return;

        GlowingRegistry.clear(EndCityAssistant.class);
        checkLevitationEffect();
        updateMilkDrink();
        updateContainerLogic();
        checkOpenedContainerLoot();
        updateScanningLogic();
    }

    @Override
    void onRender(Render3DEvent event) {
        if (mc.player == null || mc.level == null) return;
        boolean isSpectral = effective(renderMode, owner.render) == RenderMode.SPECTRAL;
        boolean isPulse = effective(renderMode, owner.render) == RenderMode.PULSE;
        Set<BlockPos> toRemove = new HashSet<>();

        for (Map.Entry<BlockPos, TargetType> entry : targets.entrySet()) {
            BlockPos pos = entry.getKey();
            TargetType type = entry.getValue();

            if (!mc.level.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) continue;
            if (mc.level.getBlockState(pos).isAir()) { toRemove.add(pos); continue; }

            Block currentBlock = mc.level.getBlockState(pos).getBlock();
            if (!validateBlockType(currentBlock, type)) { toRemove.add(pos); continue; }

            AABB renderBox = new AABB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1.0, pos.getY() + 1.0, pos.getZ() + 1.0);
            SettingColor color = getColor(type);
            if (color == null) continue;

            StorageHighlights.INSTANCE.highlight(pos, renderBox, StorageHighlights.GENERAL, "End City", box -> {
                if (isSpectral) {
                    event.renderer.box(box, withAlpha(color, spectralFillAlpha.get()), withAlpha(color, 0), ShapeMode.Sides, 0);
                } else if (isPulse) {
                    renderPulseBox(event, box, color);
                } else {
                    renderGlowLayers(event, box, color);
                    event.renderer.box(box, withAlpha(color, 0), color, ShapeMode.Lines, 0);
                }
            });
        }

        for (BlockPos pos : toRemove) {
            targets.remove(pos);
        }

        renderEntity(event, isSpectral, isPulse, trackElytras.get(), elytraFrameTargets, elytraColor.get());
        renderEntity(event, isSpectral, isPulse, trackShulkers.get(), shulkerTargets, shulkerColor.get());
        renderEntity(event, isSpectral, isPulse, trackShulkers.get(), bulletTargets, shulkerColor.get());
    }

    private void renderGlowLayers(Render3DEvent event, AABB box, SettingColor color) {
        int layers = glowLayers.get();
        double spread = glowSpread.get();
        int baseAlpha = glowBaseAlpha.get();

        for (int i = layers; i >= 1; i--) {
            double expansion = spread * i;
            int layerAlpha = Math.max(4, (int) (baseAlpha * (1.0 - (double)(i - 1) / layers)));
            event.renderer.box(
                box.inflate(expansion),
                withAlpha(color, layerAlpha),
                withAlpha(color, 0),
                ShapeMode.Sides, 0
            );
        }
    }

    private float getPulseFactor() {
        double speed = pulseSpeed.get();
        double t = System.currentTimeMillis() / 1000.0;
        double phase = t * speed * Math.PI * 2.0;
        return (float)((Math.sin(phase) + 1.0) * 0.5);
    }

    private int applyPulse(int baseAlpha) {
        float f = getPulseFactor();
        int min = pulseMinAlpha.get();
        int max = pulseMaxAlpha.get();
        return Math.min(255, Math.max(0, (int)(min + (max - min) * f)));
    }

    private void renderPulseBox(Render3DEvent event, AABB box, SettingColor base) {
        int pa = applyPulse(base.a);
        SettingColor pColor = withAlpha(base, pa);
        int layers = glowLayers.get();
        double spread = glowSpread.get();
        for (int i = layers; i >= 1; i--) {
            double expansion = spread * i;
            double taper = 1.0 - ((double)(i - 1) / layers) * 0.6;
            int layerAlpha = Math.max(4, (int)(pa * taper));
            event.renderer.box(box.inflate(expansion),
                withAlpha(pColor, layerAlpha), withAlpha(pColor, 0), ShapeMode.Sides, 0);
        }
        event.renderer.box(box, withAlpha(pColor, pa / 3), pColor, ShapeMode.Both, 0);
    }

    private SettingColor withAlpha(SettingColor color, int alpha) {
        return new SettingColor(color.r, color.g, color.b, Math.min(255, Math.max(0, alpha)));
    }

    // ═══════════════════════════════════════════════════════════════
    // End Assistant Logic
    // ═══════════════════════════════════════════════════════════════

    private void updateScanningLogic() {
        BlockPos playerPos = mc.player.blockPosition();

        cleanupDistantTargets(playerPos);
        scanElytraFrames();
        scanShulkers();
        scanShulkerBullets();
        pruneBlockTargets();
    }

    private void scanElytraFrames() {
        elytraFrameTargets.clear();
        if (!trackElytras.get()) return;

        int blockRange = scanRange() * 16;
        AABB searchBox = new AABB(mc.player.blockPosition()).inflate(blockRange);
        Set<Integer> currentIds = new HashSet<>();

        for (ItemFrame frame : mc.level.getEntitiesOfClass(ItemFrame.class, searchBox, e -> true)) {
            if (frame.getItem().is(Items.ELYTRA)) {
                elytraFrameTargets.add(frame);
                currentIds.add(frame.getId());

                if (effective(renderMode, owner.render) == RenderMode.SPECTRAL) {
                    GlowingRegistry.add(EndCityAssistant.class, frame.getId(), toArgb(elytraColor.get()));
                } else {
                    GlowingRegistry.remove(EndCityAssistant.class, frame.getId());
                }

                if (notifiedElytras.add(frame.getId())) {
                    totalElytrasFound++;
                    if (effective(enableAlerts, owner.alerts)) {
                        info("§e§lELYTRA FOUND! §aItem frame detected.");
                        playAlert();
                    }
                }
            }
        }
        notifiedElytras.retainAll(currentIds);
    }

    private void scanShulkers() {
        shulkerTargets.clear();
        if (!trackShulkers.get()) return;

        int blockRange = scanRange() * 16;
        AABB searchBox = new AABB(mc.player.blockPosition()).inflate(blockRange);
        Set<Integer> currentIds = new HashSet<>();

        for (Shulker shulker : mc.level.getEntitiesOfClass(Shulker.class, searchBox, e -> true)) {
            shulkerTargets.add(shulker);
            currentIds.add(shulker.getId());

            if (effective(renderMode, owner.render) == RenderMode.SPECTRAL) {
                GlowingRegistry.add(EndCityAssistant.class, shulker.getId(), toArgb(shulkerColor.get()));
            } else {
                GlowingRegistry.remove(EndCityAssistant.class, shulker.getId());
            }

            if (notifiedShulkers.add(shulker.getId())) {
                if (effective(enableAlerts, owner.alerts)) {
                    info("§dShulker Detected!");
                    playAlert();
                }
            }
        }
        notifiedShulkers.retainAll(currentIds);
    }

    private void scanShulkerBullets() {
        bulletTargets.clear();
        if (!trackShulkers.get()) return;

        int blockRange = scanRange() * 16;
        AABB searchBox = new AABB(mc.player.blockPosition()).inflate(blockRange);

        for (ShulkerBullet bullet : mc.level.getEntitiesOfClass(ShulkerBullet.class, searchBox, e -> true)) {
            bulletTargets.add(bullet);
            if (effective(renderMode, owner.render) == RenderMode.SPECTRAL) {
                GlowingRegistry.add(EndCityAssistant.class, bullet.getId(), toArgb(shulkerColor.get()));
            }
        }
    }

    @Override void collect(LandmarkFindings findings) {
        if (trackContainers.get()) targets.keySet().forEach(pos -> report(findings, pos, "Chest", false));
        if (trackElytras.get()) entities(findings, elytraFrameTargets, "Elytra", true);
        if (trackShulkers.get()) {
            entities(findings, shulkerTargets, "Shulker", true);
            entities(findings, bulletTargets, "Shulker Bullet", false);
        }
    }

    @Override int scanRange() { return effective(range, owner.range); }

    @Override void scanBlock(BlockEntity be) {
        int minY = cityYLevel.get();

        BlockPos pos = be.getBlockPos();
        if (pos.getY() < minY) return;

        if (be instanceof ChestBlockEntity || isCopperChestBlock(mc.level.getBlockState(pos).getBlock())) {
            targets.put(pos, TargetType.CONTAINER);
        }
    }

    private boolean isCopperChestBlock(Block block) {
        String name = BuiltInRegistries.BLOCK.getKey(block).getPath();
        return name.contains("copper_chest");
    }

    private void updateContainerLogic() {
        if (!autoOpenChests.get()) return;

        if (interactTimeoutTimer > 0) interactTimeoutTimer--;

        if (GameApi.screen(mc) == null && !wasAutoOpened) {
            List<BlockPos> nearbyChests = targets.entrySet().stream()
                .filter(e -> e.getValue() == TargetType.CONTAINER)
                .map(Map.Entry::getKey)
                .filter(pos -> !checkedContainers.contains(pos))
                .filter(pos -> Math.sqrt(pos.distToCenterSqr(com.example.addon.utils.MinecraftCompat.position(mc.player))) <= 4.5)
                .sorted(Comparator.comparingDouble(pos -> pos.distToCenterSqr(com.example.addon.utils.MinecraftCompat.position(mc.player))))
                .toList();

            if (!nearbyChests.isEmpty() && owner.claimInteraction()) {
                BlockPos pos = nearbyChests.get(0);
                checkedContainers.add(pos);
                wasAutoOpened = true;
                interactTimeoutTimer = INTERACT_TIMEOUT_TICKS;

                Rotations.rotate(Rotations.getYaw(pos), Rotations.getPitch(pos), () -> {
                    if (!isActive() || !autoOpenChests.get() || !LandmarkScan.inGame() || mc.player == null) return;
                    BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
                    mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
                    GameApi.swing(mc.player, InteractionHand.MAIN_HAND);
                });
            }
        } else if (GameApi.screen(mc) == null && wasAutoOpened && interactTimeoutTimer == 0) {
            wasAutoOpened = false;
        }
    }

    private void checkOpenedContainerLoot() {
        if (GameApi.screen(mc) instanceof AbstractContainerScreen<?> screen && !(GameApi.screen(mc) instanceof InventoryScreen)) {
            if (GameApi.screen(mc) instanceof ShulkerBoxScreen || screen.getTitle().getString().equals(Component.translatable("container.enderchest").getString())) {
                hasAlertedForCurrentScreen = true;
                return;
            }

            if (!hasAlertedForCurrentScreen) {
                for (int i = 0; i < screen.getMenu().slots.size(); i++) {
                    Slot slot = screen.getMenu().slots.get(i);
                    if (slot.container instanceof Inventory) continue;

                    ItemStack stack = slot.getItem();
                    if (!stack.isEmpty() && containerWhitelist.get().contains(stack.getItem()) && effective(enableAlerts, owner.alerts)) {
                        if (!owner.claimLootAlert(screen)) {
                            hasAlertedForCurrentScreen = true;
                            return;
                        }
                        info("§cRare loot found in chest: §e" + stack.getHoverName().getString() + "§c!");
                        playAlert();
                        hasAlertedForCurrentScreen = true;
                        break;
                    }
                }
            }
        } else {
            hasAlertedForCurrentScreen = false;
        }
    }

    private void updateMilkDrink() {
        if (!autoMilkLevitation.get()) {
            if (drinkTimer > 0) {
                mc.options.keyUse.setDown(false);
                if (previousDrinkSlot != -1 && mc.player != null) {
                    mc.player.getInventory().setSelectedSlot(previousDrinkSlot);
                    previousDrinkSlot = -1;
                }
                drinkTimer = 0;
            }
            return;
        }

        boolean hasLevitation = mc.player.hasEffect(net.minecraft.world.effect.MobEffects.LEVITATION);

        if (drinkTimer == 0 && hasLevitation && GameApi.screen(mc) == null) {
            int milkSlot = findMilkBucket();
            if (milkSlot != -1 && owner.claimInteraction()) {
                previousDrinkSlot = com.example.addon.utils.MinecraftCompat.selectedSlot(mc.player.getInventory());
                mc.player.getInventory().setSelectedSlot(milkSlot);
                mc.options.keyUse.setDown(true);
                drinkTimer = 32;
            }
        } else if (drinkTimer > 0) {
            owner.claimInteraction();
            drinkTimer--;
            if (!hasLevitation || drinkTimer == 0 || mc.player.getInventory().getItem(com.example.addon.utils.MinecraftCompat.selectedSlot(mc.player.getInventory())).getItem() != Items.MILK_BUCKET) {
                mc.options.keyUse.setDown(false);
                if (previousDrinkSlot != -1) {
                    mc.player.getInventory().setSelectedSlot(previousDrinkSlot);
                    previousDrinkSlot = -1;
                }
                drinkTimer = 0;
            }
        }
    }

    private int findMilkBucket() {
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getItem(i).is(Items.MILK_BUCKET)) return i;
        }
        return -1;
    }

    private void checkLevitationEffect() {
        if (!effective(enableAlerts, owner.alerts)) return;

        if (levitationWarnTimer > 0) {
            levitationWarnTimer--;
            return;
        }

        boolean hasLevitation = mc.player.hasEffect(net.minecraft.world.effect.MobEffects.LEVITATION);

        if (hasLevitation) {
            warning("Levitation effect applied! Watch your altitude.");
            playAlert();
            levitationWarnTimer = 200;
        }
    }

    private void playAlert() {
        if (mc.player == null) return;
        if (!effective(enableAlerts, owner.alerts)) return;
        AlertSound selected = override.get() || owner.sound.get() == LandmarkAssistant.Sound.Tracker
            ? alertSound.get() : AlertSound.valueOf(owner.sound.get().name());
        SoundEvent sound = switch (selected) {
            case LEVEL_UP -> SoundEvents.PLAYER_LEVELUP;
            case SHULKER_TELEPORT -> SoundEvents.SHULKER_TELEPORT;
            case EXPERIENCE_ORB -> SoundEvents.EXPERIENCE_ORB_PICKUP;
            case BELL -> SoundEvents.BELL_BLOCK;
            case ENDER_DRAGON_GROWL -> SoundEvents.ENDER_DRAGON_GROWL;
        };
        mc.player.playSound(sound, effective(alertVolume, owner.volume).floatValue(), 1.0f);
    }

    private void renderEntity(Render3DEvent event, boolean isSpectral, boolean isPulse, boolean isEnabled, List<? extends net.minecraft.world.entity.Entity> entities, SettingColor color) {
        if (!isEnabled || entities.isEmpty()) return;

        for (net.minecraft.world.entity.Entity entity : entities) {
            if (!entity.isAlive()) continue;
            AABB box = entity.getBoundingBox();

            if (isSpectral) {
                event.renderer.box(box, withAlpha(color, 0), withAlpha(color, 200), ShapeMode.Lines, 0);
            } else if (isPulse) {
                renderPulseBox(event, box, color);
            } else {
                renderGlowLayers(event, box, color);
                event.renderer.box(box, withAlpha(color, 0), color, ShapeMode.Lines, 0);
            }
        }
    }

    private boolean validateBlockType(Block block, TargetType type) {
        return switch (type) {
            case CONTAINER -> block == Blocks.CHEST || block == Blocks.TRAPPED_CHEST || block == Blocks.BARREL || isCopperChestBlock(block);
        };
    }

    private SettingColor getColor(TargetType type) {
        return switch (type) {
            case CONTAINER -> trackContainers.get() ? containerColor.get() : null;
        };
    }

    private void pruneBlockTargets() {
        if (mc.level == null || mc.player == null) return;
        Set<BlockPos> toRemove = new HashSet<>();
        for (Map.Entry<BlockPos, TargetType> entry : targets.entrySet()) {
            BlockPos pos = entry.getKey();
            int chunkX = pos.getX() >> 4;
            int chunkZ = pos.getZ() >> 4;

            if (mc.level.getChunkSource().hasChunk(chunkX, chunkZ)) {
                Block currentBlock = mc.level.getBlockState(pos).getBlock();
                if (mc.level.getBlockState(pos).isAir() || !validateBlockType(currentBlock, entry.getValue())) {
                    toRemove.add(pos);
                }
            } else {
                toRemove.add(pos);
                visited.remove(new ChunkPos(chunkX, chunkZ));
            }
        }
        for (BlockPos pos : toRemove) {
            targets.remove(pos);
        }
    }

    private void cleanupDistantTargets(BlockPos playerPos) {
        int r = scanRange();
        int pChunkX = playerPos.getX() >> 4;
        int pChunkZ = playerPos.getZ() >> 4;

        targets.entrySet().removeIf(entry -> {
            BlockPos pos = entry.getKey();
            int dx = (pos.getX() >> 4) - pChunkX;
            int dz = (pos.getZ() >> 4) - pChunkZ;
            if (dx * dx + dz * dz > r * r) {
                visited.remove(new ChunkPos(pos.getX() >> 4, pos.getZ() >> 4));
                return true;
            }
            return false;
        });
    }

    private int toArgb(SettingColor c) {
        return (c.a << 24) | (c.r << 16) | (c.g << 8) | c.b;
    }

    public List<EndAssistantHud.EndStat> getEndAssistantStats() {
        List<EndAssistantHud.EndStat> stats = new ArrayList<>();
        int chestsNearby = 0;

        for (TargetType type : targets.values()) {
            if (type == TargetType.CONTAINER) chestsNearby++;
        }

        int elytrasNearby = elytraFrameTargets.size();
        int shulkersNearby = shulkerTargets.size();

        stats.add(new EndAssistantHud.EndStat("Elytras Found", totalElytrasFound, new ItemStack(Items.ELYTRA), totalElytrasFound > 0 ? EndAssistantHud.StatSeverity.Warning : EndAssistantHud.StatSeverity.Normal));
        stats.add(new EndAssistantHud.EndStat("Elytras Nearby", elytrasNearby, new ItemStack(Items.ELYTRA), elytrasNearby > 0 ? EndAssistantHud.StatSeverity.Critical : EndAssistantHud.StatSeverity.Normal));
        stats.add(new EndAssistantHud.EndStat("Chests Nearby", chestsNearby, new ItemStack(Items.CHEST), EndAssistantHud.StatSeverity.Normal));
        stats.add(new EndAssistantHud.EndStat("Shulkers", shulkersNearby, new ItemStack(Items.SHULKER_SHELL), shulkersNearby > 0 ? EndAssistantHud.StatSeverity.Warning : EndAssistantHud.StatSeverity.Normal));

        return stats;
    }
}
