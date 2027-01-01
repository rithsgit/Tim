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
import com.example.addon.utils.GlowingRegistry;

import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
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
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.illager.Evoker;
import net.minecraft.world.entity.monster.illager.Vindicator;
import net.minecraft.world.entity.player.Inventory;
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

public final class ManorAssistant extends LandmarkTracker {

    // ═══════════════════════════════════════════════════════════════
    // Enums
    // ═══════════════════════════════════════════════════════════════════════════

    public enum TargetType {
        CONTAINER,
        SECRET_CONTAINER
    }

    public enum AlertSound {
        EVOKER_CAST("Evoker Cast"),
        TOTEM_USE("Totem Use"),
        LEVEL_UP("Level Up"),
        EXPERIENCE_ORB("Experience Orb"),
        BELL("Bell");

        private final String displayName;
        AlertSound(String displayName) { this.displayName = displayName; }
        @Override public String toString() { return displayName; }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // State
    // ═══════════════════════════════════════════════════════════════════════════

    private static final int INTERACT_TIMEOUT_TICKS = 20;

    private final Map<BlockPos, TargetType> targets = new ConcurrentHashMap<>();
    private final Set<BlockPos> checkedContainers = new HashSet<>();

    private final Set<Integer> notifiedEvokers = new HashSet<>();
    private final Set<Integer> notifiedVindicators = new HashSet<>();
    private final Set<Integer> notifiedTotems = new HashSet<>();
    private int totalTotemsFound = 0;

    private boolean wasAutoOpened = false;
    private BlockPos lastOpenedContainer = null;
    private int interactTimeoutTimer = 0;
    private boolean hasAlertedForCurrentScreen = false;

    // Entity tracking lists
    private final List<Evoker> evokerTargets = new ArrayList<>();
    private final List<Vindicator> vindicatorTargets = new ArrayList<>();
    private final List<ItemEntity> totemDrops = new ArrayList<>();

    // ═══════════════════════════════════════════════════════════════════════════
    // Setting Groups
    // ═══════════════════════════════════════════════════════════════════════════

    private final SettingGroup sgGeneral = group("General");
    private final SettingGroup sgBlocks = group("Targets - Manor");
    private final SettingGroup sgEntities = group("Targets - Mobs & Loot");
    private final SettingGroup sgAutomation = group("Automation");

    // ═══════════════════════════════════════════════════════════════════════════
    // Settings — General
    // ═══════════════════════════════════════════════════════════════════════════

    private final Setting<Integer> range = sgGeneral.add(new IntSetting.Builder()
        .name(kind.id + "-range")
        .description("Detection range in chunks.")
        .defaultValue(16).min(1).max(128).sliderMin(1).sliderMax(64)
        .visible(this::local).build()
    );

    private final Setting<Integer> manorYLevel = sgGeneral.add(new IntSetting.Builder()
        .name(kind.id + "-manor-y-level")
        .description("Minimum Y level to scan. Mansions generate above Y = 60.")
        .defaultValue(60).min(-64).max(320).sliderMin(-64).sliderMax(320)
        .onChanged(v -> {
            visited.clear();
            targets.entrySet().removeIf(entry -> entry.getKey().getY() < v);
        })
        .visible(this::editing).build()
    );

    private final Setting<RenderMode> renderMode = sgGeneral.add(new EnumSetting.Builder<RenderMode>()
        .name(kind.id + "-render-mode")
        .description("GLOW = layered bloom boxes. SPECTRAL = outline shader. PULSE = fading highlight.")
        .defaultValue(RenderMode.GLOW)
        .visible(this::local).build()
    );

    private final Setting<Integer> beamWidth = sgGeneral.add(new IntSetting.Builder()
        .name(kind.id + "-beam-width")
        .description("Width of the beams for dropped Totems.")
        .defaultValue(15).min(5).max(50)
        .visible(this::editing).build()
    );

    private final Setting<Integer> glowLayers = sgGeneral.add(new IntSetting.Builder()
        .name(kind.id + "-glow-layers").description("Number of bloom layers rendered around each target.")
        .defaultValue(4).min(1).sliderMax(8)
        .visible(() -> editing() && (effective(renderMode, owner.render) == RenderMode.GLOW || effective(renderMode, owner.render) == RenderMode.PULSE))
        .build()
    );

    private final Setting<Double> glowSpread = sgGeneral.add(new DoubleSetting.Builder()
        .name(kind.id + "-glow-spread").description("How far each bloom layer expands outward (in blocks).")
        .defaultValue(0.04).min(0.01).sliderMax(0.15)
        .visible(() -> editing() && (effective(renderMode, owner.render) == RenderMode.GLOW || effective(renderMode, owner.render) == RenderMode.PULSE))
        .build()
    );

    private final Setting<Integer> glowBaseAlpha = sgGeneral.add(new IntSetting.Builder()
        .name(kind.id + "-glow-base-alpha").description("Alpha of the innermost glow layer (0-255).")
        .defaultValue(60).min(10).sliderMax(150)
        .visible(() -> editing() && (effective(renderMode, owner.render) == RenderMode.GLOW))
        .build()
    );

    private final Setting<Integer> spectralBlockFillAlpha = sgGeneral.add(new IntSetting.Builder()
        .name(kind.id + "-spectral-block-fill-alpha")
        .description("Fill alpha for block targets in SPECTRAL mode (0 = invisible, 30 = subtle).")
        .defaultValue(30).min(0).max(120).sliderMax(80)
        .visible(() -> editing() && (effective(renderMode, owner.render) == RenderMode.SPECTRAL))
        .build()
    );

    private final Setting<Double> pulseSpeed = sgGeneral.add(new DoubleSetting.Builder()
        .name(kind.id + "-pulse-speed")
        .description("Pulse cycle speed. 1.0 = one full fade in/out per second.")
        .defaultValue(1.0).min(0.1).max(5.0).sliderMax(3.0)
        .visible(() -> editing() && (effective(renderMode, owner.render) == RenderMode.PULSE)).build()
    );

    private final Setting<Integer> pulseMinAlpha = sgGeneral.add(new IntSetting.Builder()
        .name(kind.id + "-pulse-min-alpha")
        .description("Lowest alpha reached during the pulse (0 = invisible).")
        .defaultValue(15).min(0).max(255).sliderMax(100)
        .visible(() -> editing() && (effective(renderMode, owner.render) == RenderMode.PULSE))
        .build()
    );

    private final Setting<Integer> pulseMaxAlpha = sgGeneral.add(new IntSetting.Builder()
        .name(kind.id + "-pulse-max-alpha")
        .description("Peak alpha reached during the pulse.")
        .defaultValue(220).min(15).max(255).sliderMax(255)
        .visible(() -> editing() && (effective(renderMode, owner.render) == RenderMode.PULSE))
        .build()
    );

    // ═══════════════════════════════════════════════════════════════════════════
    // Settings — Targets
    // ═══════════════════════════════════════════════════════════════════════════

    private final Setting<Boolean> trackContainers = sgBlocks.add(new BoolSetting.Builder()
        .name(kind.id + "-track-chests").description("Highlight standard chests.").defaultValue(true)
        .visible(this::editing).build()
    );

    private final Setting<SettingColor> containerColor = sgBlocks.add(new ColorSetting.Builder()
        .name(kind.id + "-chest-color").description("Color for standard chests.")
        .defaultValue(new SettingColor(0, 0, 255, 255))
        .visible(() -> editing() && (trackContainers.get())).build()
    );

    private final Setting<Boolean> trackSecretContainers = sgBlocks.add(new BoolSetting.Builder()
        .name(kind.id + "-track-secret-chests").description("Highlight chests hidden inside walls (secret rooms).").defaultValue(true)
        .visible(this::editing).build()
    );

    private final Setting<SettingColor> secretContainerColor = sgBlocks.add(new ColorSetting.Builder()
        .name(kind.id + "-secret-chest-color").description("Color for hidden chests.")
        .defaultValue(new SettingColor(255, 0, 255, 255))
        .visible(() -> editing() && (trackSecretContainers.get())).build()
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
            Items.VEX_ARMOR_TRIM_SMITHING_TEMPLATE,
            Items.TOTEM_OF_UNDYING, Items.WIND_CHARGE, Items.BOOK
        ))
        .visible(this::editing).build()
    );

    // ═══════════════════════════════════════════════════════════════════════════
    // Settings — Entities
    // ═══════════════════════════════════════════════════════════════════════════

    private final Setting<Boolean> trackEvokers = sgEntities.add(new BoolSetting.Builder()
        .name(kind.id + "-track-evokers").description("Highlights Evokers (Totem dropers).").defaultValue(true)
        .visible(this::editing).build()
    );

    private final Setting<SettingColor> evokerColor = sgEntities.add(new ColorSetting.Builder()
        .name(kind.id + "-evoker-color").description("Color for Evokers.")
        .defaultValue(new SettingColor(150, 0, 255, 255))
        .visible(() -> editing() && (trackEvokers.get())).build()
    );

    private final Setting<Boolean> trackVindicators = sgEntities.add(new BoolSetting.Builder()
        .name(kind.id + "-track-vindicators").description("Highlights Vindicators (Axe mob).").defaultValue(true)
        .visible(this::editing).build()
    );

    private final Setting<SettingColor> vindicatorColor = sgEntities.add(new ColorSetting.Builder()
        .name(kind.id + "-vindicator-color").description("Color for Vindicators.")
        .defaultValue(new SettingColor(255, 100, 0, 255))
        .visible(() -> editing() && (trackVindicators.get())).build()
    );

    private final Setting<Boolean> trackDroppedTotems = sgEntities.add(new BoolSetting.Builder()
        .name(kind.id + "-track-dropped-totems").description("Highlights dropped Totems of Undying with a massive beam.").defaultValue(true)
        .visible(this::editing).build()
    );

    private final Setting<SettingColor> totemColor = sgEntities.add(new ColorSetting.Builder()
        .name(kind.id + "-totem-color").description("Color for dropped Totems.")
        .defaultValue(new SettingColor(255, 215, 0, 255))
        .visible(() -> editing() && (trackDroppedTotems.get())).build()
    );

    // ═══════════════════════════════════════════════════════════════════════════
    // Settings — Automation & Safety
    // ═══════════════════════════════════════════════════════════════════════════

    private final Setting<Boolean> enableAlerts = sgAutomation.add(new BoolSetting.Builder()
        .name(kind.id + "-enable-alerts")
        .description("Master toggle for audio cues and loot announcements.")
        .defaultValue(true)
        .visible(this::local).build()
    );

    private final Setting<AlertSound> alertSound = sgAutomation.add(new EnumSetting.Builder<AlertSound>()
        .name(kind.id + "-alert-sound")
        .description("Which sound to play for module alerts.")
        .defaultValue(AlertSound.EVOKER_CAST)
        .visible(() -> local() && (effective(enableAlerts, owner.alerts)))
        .build()
    );

    private final Setting<Double> alertVolume = sgAutomation.add(new DoubleSetting.Builder()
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

    // ═══════════════════════════════════════════════════════════════════════════
    // Constructor & Lifecycle
    // ═══════════════════════════════════════════════════════════════════════════

    ManorAssistant(LandmarkAssistant owner) { super(owner, Kind.Manor); }

    @Override
    public void onActivate() {
        targets.clear();
        visited.clear();
        checkedContainers.clear();
        wasAutoOpened = false;
        interactTimeoutTimer = 0;
        notifiedEvokers.clear();
        notifiedVindicators.clear();
        notifiedTotems.clear();
        totalTotemsFound = 0;
        hasAlertedForCurrentScreen = false;
        GlowingRegistry.clear(ManorAssistant.class);
    }

    @Override
    public void onDeactivate() {
        GlowingRegistry.clear(ManorAssistant.class);
        targets.clear();
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Event Handlers
    // ═══════════════════════════════════════════════════════════════════════════

    @Override
    void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) return;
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

            java.util.function.Consumer<AABB> draw = box -> {
                if (isSpectral) {
                    event.renderer.box(box, withAlpha(color, spectralBlockFillAlpha.get()), withAlpha(color, 0), ShapeMode.Sides, 0);
                } else if (isPulse) {
                    renderPulseBox(event, box, color);
                } else {
                    renderGlowLayers(event, box, color);
                    event.renderer.box(box, withAlpha(color, 0), color, ShapeMode.Lines, 0);
                }
            };
            StorageHighlights.INSTANCE.highlight(pos, renderBox,
                type == TargetType.SECRET_CONTAINER ? StorageHighlights.SPECIAL : StorageHighlights.GENERAL, "ManorAssistant", draw);
        }

        for (BlockPos pos : toRemove) {
            targets.remove(pos);
        }

        // Render Entities
        renderEntity(event, isSpectral, isPulse, trackEvokers.get(), false, evokerTargets, evokerColor.get());
        renderEntity(event, isSpectral, isPulse, trackVindicators.get(), false, vindicatorTargets, vindicatorColor.get());
        renderEntity(event, isSpectral, isPulse, trackDroppedTotems.get(), true, totemDrops, totemColor.get());
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Scanning Logic
    // ═══════════════════════════════════════════════════════════════════════════

    private void updateScanningLogic() {
        BlockPos playerPos = mc.player.blockPosition();

        cleanupDistantTargets(playerPos);
        GlowingRegistry.clear(ManorAssistant.class);
        scanEvokers();
        scanVindicators();
        scanDroppedTotems();
        pruneBlockTargets();
    }

    private void scanEvokers() {
        evokerTargets.clear();
        if (!trackEvokers.get()) return;

        int blockRange = scanRange() * 16;
        AABB searchBox = new AABB(mc.player.blockPosition()).inflate(blockRange);
        Set<Integer> currentIds = new HashSet<>();

        for (Evoker evoker : mc.level.getEntitiesOfClass(Evoker.class, searchBox, e -> true)) {
            evokerTargets.add(evoker);
            currentIds.add(evoker.getId());

            if (effective(renderMode, owner.render) == RenderMode.SPECTRAL) {
                GlowingRegistry.add(ManorAssistant.class, evoker.getId(), toArgb(evokerColor.get()));
            } else {
                GlowingRegistry.remove(ManorAssistant.class, evoker.getId());
            }

            if (notifiedEvokers.add(evoker.getId())) {
                if (effective(enableAlerts, owner.alerts)) {
                    info("§dEvoker Detected! Watch for Vexes.");
                    playAlert();
                }
            }
        }
        notifiedEvokers.retainAll(currentIds);
    }

    private void scanVindicators() {
        vindicatorTargets.clear();
        if (!trackVindicators.get()) return;

        int blockRange = scanRange() * 16;
        AABB searchBox = new AABB(mc.player.blockPosition()).inflate(blockRange);
        Set<Integer> currentIds = new HashSet<>();

        for (Vindicator vindicator : mc.level.getEntitiesOfClass(Vindicator.class, searchBox, e -> true)) {
            vindicatorTargets.add(vindicator);
            currentIds.add(vindicator.getId());

            if (effective(renderMode, owner.render) == RenderMode.SPECTRAL) {
                GlowingRegistry.add(ManorAssistant.class, vindicator.getId(), toArgb(vindicatorColor.get()));
            } else {
                GlowingRegistry.remove(ManorAssistant.class, vindicator.getId());
            }

            if (notifiedVindicators.add(vindicator.getId())) {
                if (effective(enableAlerts, owner.alerts)) {
                    info("§6Vindicator Detected!");
                    playAlert();
                }
            }
        }
        notifiedVindicators.retainAll(currentIds);
    }

    private void scanDroppedTotems() {
        totemDrops.clear();
        if (!trackDroppedTotems.get()) return;

        int blockRange = scanRange() * 16;
        AABB searchBox = new AABB(mc.player.blockPosition()).inflate(blockRange);
        Set<Integer> currentIds = new HashSet<>();

        for (ItemEntity item : mc.level.getEntitiesOfClass(ItemEntity.class, searchBox, e -> true)) {
            if (item.getItem().is(Items.TOTEM_OF_UNDYING)) {
                totemDrops.add(item);
                currentIds.add(item.getId());

                if (effective(renderMode, owner.render) == RenderMode.SPECTRAL) {
                    GlowingRegistry.add(ManorAssistant.class, item.getId(), toArgb(totemColor.get()));
                }

                if (notifiedTotems.add(item.getId())) {
                    totalTotemsFound++;
                    if (effective(enableAlerts, owner.alerts)) {
                        info("§6§lTOTEM OF UNDYING DROPPED! §ePick it up!");
                        playAlert();
                    }
                }
            }
        }
        notifiedTotems.retainAll(currentIds);
    }

    @Override void collect(LandmarkFindings findings) {
        targets.forEach((pos, type) -> {
            if (getColor(type) != null) report(findings, pos, type.name(), false);
        });
        if (trackEvokers.get()) entities(findings, evokerTargets, "Evoker", true);
        if (trackVindicators.get()) entities(findings, vindicatorTargets, "Vindicator", true);
        if (trackDroppedTotems.get()) entities(findings, totemDrops, "Totem", false);
    }

    @Override int scanRange() { return effective(range, owner.range); }

    @Override void scanBlock(BlockEntity be) {
        int minY = manorYLevel.get();

        BlockPos pos = be.getBlockPos();
        if (pos.getY() < minY) return;

        if (be instanceof ChestBlockEntity) {
            if (isSecretChest(pos)) {
                targets.put(pos, TargetType.SECRET_CONTAINER);
            } else {
                targets.put(pos, TargetType.CONTAINER);
            }
        }
    }

    private boolean isSecretChest(BlockPos pos) {
        boolean enclosed = true;
        for (Direction dir : Direction.values()) {
            if (dir == Direction.DOWN) continue; // Check up and all 4 sides
            if (!mc.level.getBlockState(pos.relative(dir)).canOcclude()) {
                enclosed = false;
                break;
            }
        }
        return enclosed;
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Automation & Safety Logic
    // ═══════════════════════════════════════════════════════════════════════════

    private void updateContainerLogic() {
        if (!autoOpenChests.get()) return;

        if (interactTimeoutTimer > 0) interactTimeoutTimer--;

        if (GameApi.screen(mc) == null && !wasAutoOpened) {
            List<BlockPos> nearbyChests = targets.entrySet().stream()
                .filter(e -> e.getValue() == TargetType.CONTAINER || e.getValue() == TargetType.SECRET_CONTAINER)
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
            // Ignore Ender Chest and Shulker Box contents to prevent false triggers
            if (GameApi.screen(mc) instanceof ShulkerBoxScreen || screen.getTitle().getString().equals(Component.translatable("container.enderchest").getString())) {
                hasAlertedForCurrentScreen = true;
                return;
            }

            if (!hasAlertedForCurrentScreen) {
                for (int i = 0; i < screen.getMenu().slots.size(); i++) {
                    Slot slot = screen.getMenu().slots.get(i);
                    // Ignore player's own inventory contents to prevent false triggers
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

    private void playAlert() {
        if (mc.player == null) return;
        if (!effective(enableAlerts, owner.alerts)) return;
        AlertSound selected = override.get() || owner.sound.get() == LandmarkAssistant.Sound.Tracker
            ? alertSound.get() : AlertSound.valueOf(owner.sound.get().name());
        SoundEvent sound = switch (selected) {
            case LEVEL_UP -> SoundEvents.PLAYER_LEVELUP;
            case TOTEM_USE -> SoundEvents.TOTEM_USE;
            case EXPERIENCE_ORB -> SoundEvents.EXPERIENCE_ORB_PICKUP;
            case BELL -> SoundEvents.BELL_BLOCK;
            case EVOKER_CAST -> SoundEvents.EVOKER_CAST_SPELL;
        };
        mc.player.playSound(sound, effective(alertVolume, owner.volume).floatValue(), 1.0f);
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Bloom & Pulse Rendering
    // ═══════════════════════════════════════════════════════════════════════════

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

    private void renderEntity(Render3DEvent event, boolean isSpectral, boolean isPulse, boolean isEnabled, boolean renderBeam, List<? extends net.minecraft.world.entity.Entity> entities, SettingColor color) {
        if (!isEnabled || entities.isEmpty()) return;

        double beamSize = beamWidth.get() / 100.0;
        for (net.minecraft.world.entity.Entity entity : entities) {
            if (!entity.isAlive()) continue;
            AABB box = entity.getBoundingBox();
            Vec3 pos = com.example.addon.utils.MinecraftCompat.position(entity);
            AABB beamBox = renderBeam ? new AABB(
                pos.x - beamSize, pos.y, pos.z - beamSize,
                pos.x + beamSize, mc.level.getHeight(), pos.z + beamSize
            ) : null;

            if (isSpectral) {
                event.renderer.box(box, withAlpha(color, 0), withAlpha(color, 200), ShapeMode.Lines, 0);
                if (renderBeam) event.renderer.box(beamBox, withAlpha(color, 20), withAlpha(color, 180), ShapeMode.Both, 0);
            } else if (isPulse) {
                renderPulseBox(event, box, color);
                if (renderBeam) renderPulseBox(event, beamBox, color);
            } else {
                renderGlowLayers(event, box, color);
                event.renderer.box(box, withAlpha(color, 0), color, ShapeMode.Lines, 0);
                if (renderBeam) {
                    renderGlowLayers(event, beamBox, color);
                    event.renderer.box(beamBox, withAlpha(color, 60), color, ShapeMode.Both, 0);
                }
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Utility Helpers
    // ═══════════════════════════════════════════════════════════════════════════

    private boolean validateBlockType(Block block, TargetType type) {
        return switch (type) {
            case CONTAINER, SECRET_CONTAINER -> block == Blocks.CHEST || block == Blocks.TRAPPED_CHEST || block == Blocks.BARREL;
        };
    }

    private SettingColor getColor(TargetType type) {
        return switch (type) {
            case CONTAINER -> trackContainers.get() ? containerColor.get() : null;
            case SECRET_CONTAINER -> trackSecretContainers.get() ? secretContainerColor.get() : null;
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

    private SettingColor withAlpha(SettingColor color, int alpha) {
        return new SettingColor(color.r, color.g, color.b, Math.min(255, Math.max(0, alpha)));
    }

    private int toArgb(SettingColor c) {
        return (c.a << 24) | (c.r << 16) | (c.g << 8) | c.b;
    }

}
