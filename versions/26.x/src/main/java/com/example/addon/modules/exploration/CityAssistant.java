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
import com.example.addon.hud.CityAssistantHud;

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
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.monster.warden.Warden;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SculkSensorPhase;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class CityAssistant extends LandmarkTracker {

    // ═══════════════════════════════════════════════════════════════
    // Enums
    // ═══════════════════════════════════════════════════════════════════════════

    public enum TargetType {
        SHRIEKER,
        ACTIVE_SHRIEKER,
        DISABLED_SHRIEKER,
        SENSOR,
        ACTIVE_SENSOR,
        CONTAINER
    }

    public enum AlertSound {
        WARDEN_ROAR("Warden Roar"),
        DRAGON_GROWL("Dragon Growl"),
        LEVEL_UP("Level Up"),
        RAVAGER_ROAR("Ravager Roar"),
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

    private final Set<Integer> notifiedWardens = new HashSet<>();
    private final Map<Integer, Long> wardenSpawnTimes = new ConcurrentHashMap<>(); // For Despawn Timer
    private int darknessWarnTimer = 0;
    private int totalWardenSpawns = 0;
    private boolean aggroWarned = false;

    private boolean wasAutoOpened = false;
    private int interactTimeoutTimer = 0;

    private int drinkTimer = 0;
    private int previousDrinkSlot = -1;
    private boolean hasAlertedForCurrentScreen = false;

    // --- MULTI-VERSION REGISTRY HELPERS (1.21.4 - 1.21.11) ---
    private static Block optBlock(String path) {
        Identifier id = Identifier.withDefaultNamespace(path);
        return BuiltInRegistries.BLOCK.containsKey(id) ? BuiltInRegistries.BLOCK.getValue(id) : null;
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Setting Groups
    // ═══════════════════════════════════════════════════════════════════════════

    private final SettingGroup sgGeneral = group("General");
    private final SettingGroup sgBlocks = group("Targets - City");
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

    private final Setting<Integer> cityYLevel = sgGeneral.add(new IntSetting.Builder()
        .name(kind.id + "-city-y-level")
        .description("Maximum Y level to scan. Ancient Cities generate around Y = -52.")
        .defaultValue(-20).min(-64).max(320).sliderMin(-64).sliderMax(100)
        .onChanged(v -> {
            visited.clear();
            targets.entrySet().removeIf(entry -> entry.getKey().getY() > v);
        })
        .visible(this::editing).build()
    );

    private final Setting<RenderMode> renderMode = sgGeneral.add(new EnumSetting.Builder<RenderMode>()
        .name(kind.id + "-render-mode")
        .description("GLOW = layered bloom boxes. SPECTRAL = outline shader. PULSE = fading highlight.")
        .defaultValue(RenderMode.GLOW)
        .visible(this::local).build()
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
        .visible(() -> editing() && (effective(renderMode, owner.render) == RenderMode.PULSE)).build()
    );

    private final Setting<Integer> pulseMaxAlpha = sgGeneral.add(new IntSetting.Builder()
        .name(kind.id + "-pulse-max-alpha")
        .description("Peak alpha reached during the pulse.")
        .defaultValue(220).min(15).max(255).sliderMax(255)
        .visible(() -> editing() && (effective(renderMode, owner.render) == RenderMode.PULSE)).build()
    );

    // ═══════════════════════════════════════════════════════════════════════════
    // Settings — Targets
    // ═══════════════════════════════════════════════════════════════════════════

    private final Setting<Boolean> trackShriekers = sgBlocks.add(new BoolSetting.Builder()
        .name(kind.id + "-track-shriekers").description("Highlight Sculk Shriekers.").defaultValue(true)
        .visible(this::editing).build()
    );

    private final Setting<SettingColor> shriekerColor = sgBlocks.add(new ColorSetting.Builder()
        .name(kind.id + "-shrieker-color").description("Color for idle Sculk Shriekers.").defaultValue(new SettingColor(0, 180, 255, 255))
        .visible(() -> editing() && (trackShriekers.get())).build()
    );

    private final Setting<SettingColor> activeShriekerColor = sgBlocks.add(new ColorSetting.Builder()
        .name(kind.id + "-active-shrieker-color").description("Color for currently shrieking blocks.")
        .defaultValue(new SettingColor(255, 0, 0, 255))
        .visible(() -> editing() && (trackShriekers.get())).build()
    );

    private final Setting<SettingColor> disabledShriekerColor = sgBlocks.add(new ColorSetting.Builder()
        .name(kind.id + "-disabled-shrieker-color").description("Color for Shriekers that can no longer summon Wardens.")
        .defaultValue(new SettingColor(100, 100, 100, 255))
        .visible(() -> editing() && (trackShriekers.get())).build()
    );

    private final Setting<Boolean> trackSensors = sgBlocks.add(new BoolSetting.Builder()
        .name(kind.id + "-track-sensors").description("Highlight Sculk Sensors.").defaultValue(true)
        .visible(this::editing).build()
    );

    private final Setting<SettingColor> sensorColor = sgBlocks.add(new ColorSetting.Builder()
        .name(kind.id + "-sensor-color").description("Color for idle Sculk Sensors.").defaultValue(new SettingColor(255, 255, 255, 255))
        .visible(() -> editing() && (trackSensors.get())).build()
    );

    private final Setting<SettingColor> activeSensorColor = sgBlocks.add(new ColorSetting.Builder()
        .name(kind.id + "-active-sensor-color").description("Color for actively listening/triggered Sculk Sensors.")
        .defaultValue(new SettingColor(255, 100, 0, 255))
        .visible(() -> editing() && (trackSensors.get())).build()
    );

    private final Setting<Boolean> trackContainers = sgBlocks.add(new BoolSetting.Builder()
        .name(kind.id + "-track-containers").description("Highlight standard chests and copper chests.").defaultValue(true)
        .visible(this::editing).build()
    );

    private final Setting<SettingColor> containerColor = sgBlocks.add(new ColorSetting.Builder()
        .name(kind.id + "-container-color").description("Color for standard chests.")
        .defaultValue(new SettingColor(0, 0, 255, 255))
        .visible(() -> editing() && (trackContainers.get())).build()
    );

    private final Setting<List<Item>> containerWhitelist = sgBlocks.add(new ItemListSetting.Builder()
        .name(kind.id + "-container-whitelist")
        .description("Items to alert you about when opening Chests.")
        .defaultValue(List.of(
            Items.NETHERITE_BLOCK, Items.NETHERITE_INGOT, Items.DIAMOND,
            Items.DIAMOND_SWORD, Items.DIAMOND_PICKAXE, Items.DIAMOND_AXE, Items.DIAMOND_SHOVEL, Items.DIAMOND_HOE,
            Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS,
            Items.ENDER_CHEST, Items.ENCHANTED_GOLDEN_APPLE, Items.ELYTRA, Items.MACE,
            Items.NETHERITE_SWORD, Items.NETHERITE_PICKAXE, Items.NETHERITE_AXE, Items.NETHERITE_SHOVEL, Items.NETHERITE_HOE,
            Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS,
            Items.SHULKER_BOX, GameTypes.WHITE_SHULKER_BOX, GameTypes.ORANGE_SHULKER_BOX, GameTypes.MAGENTA_SHULKER_BOX,
            GameTypes.LIGHT_BLUE_SHULKER_BOX, GameTypes.YELLOW_SHULKER_BOX, GameTypes.LIME_SHULKER_BOX, GameTypes.PINK_SHULKER_BOX,
            GameTypes.GRAY_SHULKER_BOX, GameTypes.LIGHT_GRAY_SHULKER_BOX, GameTypes.CYAN_SHULKER_BOX, GameTypes.PURPLE_SHULKER_BOX,
            GameTypes.BLUE_SHULKER_BOX, GameTypes.BROWN_SHULKER_BOX, GameTypes.GREEN_SHULKER_BOX, GameTypes.RED_SHULKER_BOX,
            GameTypes.BLACK_SHULKER_BOX,
            Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE,
            Items.SILENCE_ARMOR_TRIM_SMITHING_TEMPLATE, Items.WARD_ARMOR_TRIM_SMITHING_TEMPLATE,
            Items.ECHO_SHARD, Items.DISC_FRAGMENT_5, Items.MUSIC_DISC_5, Items.MUSIC_DISC_RELIC,
            Items.SCULK_CATALYST, Items.SCULK_SHRIEKER, Items.SCULK_SENSOR
        ))
        .visible(this::editing).build()
    );

    // ═══════════════════════════════════════════════════════════════════════════
    // Settings — Automation & Safety
    // ═══════════════════════════════════════════════════════════════════════════

    private final Setting<Boolean> enableAlerts = sgAutomation.add(new BoolSetting.Builder()
        .name(kind.id + "-alerts")
        .description("Master toggle for audio cues and loot announcements.")
        .defaultValue(true)
        .visible(this::local).build()
    );

    private final Setting<AlertSound> alertSound = sgAutomation.add(new EnumSetting.Builder<AlertSound>()
        .name(kind.id + "-alert-sound")
        .description("Which sound to play for module alerts.")
        .defaultValue(AlertSound.WARDEN_ROAR)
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

    private final Setting<Boolean> enableWardenPing = sgAutomation.add(new BoolSetting.Builder()
        .name(kind.id + "-warden-ping")
        .description("Plays a distinct sound and warns you heavily when a Warden spawns or approaches.")
        .defaultValue(true)
        .visible(this::editing).build()
    );

    private final Setting<Boolean> autoOpenChests = sgAutomation.add(new BoolSetting.Builder()
        .name(kind.id + "-auto-open-chests").description("Open nearby chests automatically.").defaultValue(false).visible(this::editing).build());

    private final Setting<Boolean> autoMilkDarkness = sgAutomation.add(new BoolSetting.Builder()
        .name(kind.id + "-auto-milk-darkness")
        .description("Automatically drinks milk to clear the Darkness effect.")
        .defaultValue(false)
        .visible(this::editing).build()
    );

    // ═══════════════════════════════════════════════════════════════════════════
    // Constructor & Lifecycle
    // ═══════════════════════════════════════════════════════════════════════════

    CityAssistant(LandmarkAssistant owner) { super(owner, Kind.AncientCity); }

    @Override
    public void onActivate() {
        targets.clear();
        visited.clear();
        checkedContainers.clear();
        wasAutoOpened = false;
        interactTimeoutTimer = 0;
        notifiedWardens.clear();
        wardenSpawnTimes.clear();
        darknessWarnTimer = 0;
        totalWardenSpawns = 0;
        aggroWarned = false;
        drinkTimer = 0;
        previousDrinkSlot = -1;
        hasAlertedForCurrentScreen = false;
    }

    @Override
    public void onDeactivate() {
        if (drinkTimer > 0) {
            mc.options.keyUse.setDown(false);
            if (previousDrinkSlot != -1 && mc.player != null) {
                mc.player.getInventory().setSelectedSlot(previousDrinkSlot);
            }
        }
        targets.clear();
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Event Handlers
    // ═══════════════════════════════════════════════════════════════════════════

    @Override
    void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) return;
        checkDarknessEffect();
        updateMilkDrink();
        if (autoOpenChests.get()) updateContainerLogic();
        checkOpenedContainerLoot();
        updateDynamicStates();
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
            if (type == TargetType.CONTAINER) StorageHighlights.INSTANCE.highlight(pos, renderBox, StorageHighlights.GENERAL, "CityAssistant", draw);
            else draw.accept(renderBox);
        }

        for (BlockPos pos : toRemove) {
            targets.remove(pos);
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Dynamic State Updater
    // ═══════════════════════════════════════════════════════════════════════════

    private void updateDynamicStates() {
        if (mc.level == null || mc.player == null) return;

        for (BlockPos pos : new HashSet<>(targets.keySet())) {
            if (!mc.level.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) continue;

            BlockState state = mc.level.getBlockState(pos);
            Block block = state.getBlock();

            if (block == Blocks.SCULK_SHRIEKER) {
                boolean isShrieking = state.getValue(BlockStateProperties.SHRIEKING);
                boolean canSummon = state.getValue(BlockStateProperties.CAN_SUMMON);
                TargetType currentType = targets.get(pos);
                TargetType newType;

                if (isShrieking) {
                    newType = TargetType.ACTIVE_SHRIEKER;
                } else if (!canSummon) {
                    newType = TargetType.DISABLED_SHRIEKER;
                } else {
                    newType = TargetType.SHRIEKER;
                }

                if (currentType != newType) {
                    targets.put(pos, newType);
                    if (newType == TargetType.ACTIVE_SHRIEKER && effective(enableAlerts, owner.alerts)) {
                        info("§cShrieker Activated! Warden spawn risk!");
                        playAlert();
                    }
                }
            } else if (block == Blocks.SCULK_SENSOR) {
                SculkSensorPhase phase = state.getValue(BlockStateProperties.SCULK_SENSOR_PHASE);
                TargetType currentType = targets.get(pos);
                TargetType newType = (phase == SculkSensorPhase.ACTIVE) ? TargetType.ACTIVE_SENSOR : TargetType.SENSOR;

                if (currentType != newType) {
                    targets.put(pos, newType);
                }
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Scanning Logic
    // ═══════════════════════════════════════════════════════════════════════════

    private void updateScanningLogic() {
        BlockPos playerPos = mc.player.blockPosition();

        cleanupDistantTargets(playerPos);
        scanWardens();
        pruneBlockTargets();
    }

    private final List<Warden> wardens = new ArrayList<>();

    private void scanWardens() {
        wardens.clear();
        if (!enableWardenPing.get()) return;

        int blockRange = scanRange() * 16;
        AABB searchBox = new AABB(mc.player.blockPosition()).inflate(blockRange);
        Set<Integer> currentIds = new HashSet<>();

        for (Warden warden : mc.level.getEntitiesOfClass(Warden.class, searchBox, e -> true)) {
            wardens.add(warden);
            currentIds.add(warden.getId());

            if (notifiedWardens.add(warden.getId())) {
                totalWardenSpawns++;
                wardenSpawnTimes.put(warden.getId(), System.currentTimeMillis());
                aggroWarned = false;
                if (effective(enableAlerts, owner.alerts)) warning("§4§lWARDEN DETECTED! §cStealth mode recommended.");
                playAlert();
            } else {
                // Update despawn timer if the Warden gets aggro
                if (warden.getTarget() != null) {
                    wardenSpawnTimes.put(warden.getId(), System.currentTimeMillis());
                    if (!aggroWarned) {
                        if (effective(enableAlerts, owner.alerts)) warning("§cWarden is aggroed! Despawn timer reset.");
                        aggroWarned = true;
                    }
                } else {
                    aggroWarned = false;
                }
            }
        }
        notifiedWardens.retainAll(currentIds);
        wardenSpawnTimes.keySet().retainAll(currentIds);
    }

    @Override void collect(LandmarkFindings findings) {
        targets.forEach((pos, type) -> {
            if (getColor(type) != null) report(findings, pos, type.name(), type != TargetType.CONTAINER);
        });
        if (enableWardenPing.get()) entities(findings, wardens, "Warden", true);
    }

    @Override int scanRange() { return effective(range, owner.range); }

    @Override void scanBlock(BlockEntity be) {
        int maxY = cityYLevel.get();

        BlockPos pos = be.getBlockPos();
        if (pos.getY() > maxY) return;

        BlockState state = mc.level.getBlockState(pos);
        Block block = state.getBlock();

        if (block == Blocks.SCULK_SHRIEKER) {
            boolean isShrieking = state.getValue(BlockStateProperties.SHRIEKING);
            boolean canSummon = state.getValue(BlockStateProperties.CAN_SUMMON);

            if (isShrieking) targets.put(pos, TargetType.ACTIVE_SHRIEKER);
            else if (!canSummon) targets.put(pos, TargetType.DISABLED_SHRIEKER);
            else targets.put(pos, TargetType.SHRIEKER);
        }
        else if (block == Blocks.SCULK_SENSOR) {
            SculkSensorPhase phase = state.getValue(BlockStateProperties.SCULK_SENSOR_PHASE);
            targets.put(pos, phase == SculkSensorPhase.ACTIVE ? TargetType.ACTIVE_SENSOR : TargetType.SENSOR);
        }
        else if (be instanceof ChestBlockEntity || isCopperChestBlock(block)) {
            targets.put(pos, TargetType.CONTAINER);
        }
    }

    private boolean isCopperChestBlock(Block block) {
        // Dynamic check for 1.21.9+ copper chests (idles safely on 1.21.4)
        String name = BuiltInRegistries.BLOCK.getKey(block).getPath();
        return name.contains("copper_chest");
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Automation & Safety Logic
    // ═══════════════════════════════════════════════════════════════════════════

    private void updateContainerLogic() {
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

    boolean drinking() { return drinkTimer > 0; }

    private void updateMilkDrink() {
        if (!autoMilkDarkness.get()) {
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

        boolean hasDarkness = mc.player.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS);

        if (drinkTimer == 0 && hasDarkness && GameApi.screen(mc) == null) {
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
            if (!hasDarkness || drinkTimer == 0 || mc.player.getInventory().getItem(com.example.addon.utils.MinecraftCompat.selectedSlot(mc.player.getInventory())).getItem() != Items.MILK_BUCKET) {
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

    private void checkDarknessEffect() {
        if (!effective(enableAlerts, owner.alerts)) return;

        if (darknessWarnTimer > 0) {
            darknessWarnTimer--;
            return;
        }

        boolean hasDarkness = mc.player.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS);

        if (hasDarkness) {
            warning("Darkness effect applied! Vision impaired.");
            playAlert();
            darknessWarnTimer = 200;
        }
    }

    private void playAlert() {
        if (mc.player == null) return;
        if (!effective(enableAlerts, owner.alerts)) return;
        AlertSound selected = override.get() || owner.sound.get() == LandmarkAssistant.Sound.Tracker
            ? alertSound.get() : AlertSound.valueOf(owner.sound.get().name());
        SoundEvent sound = switch (selected) {
            case LEVEL_UP -> SoundEvents.PLAYER_LEVELUP;
            case RAVAGER_ROAR -> SoundEvents.RAVAGER_ROAR;
            case EXPERIENCE_ORB -> SoundEvents.EXPERIENCE_ORB_PICKUP;
            case BELL -> SoundEvents.BELL_BLOCK;
            case DRAGON_GROWL -> SoundEvents.ENDER_DRAGON_GROWL;
            case WARDEN_ROAR -> SoundEvents.WARDEN_ROAR;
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

    // ═══════════════════════════════════════════════════════════════════════════
    // Utility Helpers
    // ═══════════════════════════════════════════════════════════════════════════

    private boolean validateBlockType(Block block, TargetType type) {
        return switch (type) {
            case SHRIEKER, ACTIVE_SHRIEKER, DISABLED_SHRIEKER -> block == Blocks.SCULK_SHRIEKER;
            case SENSOR, ACTIVE_SENSOR -> block == Blocks.SCULK_SENSOR;
            case CONTAINER -> block == Blocks.CHEST || block == Blocks.TRAPPED_CHEST || block == Blocks.BARREL || isCopperChestBlock(block);
        };
    }

    private SettingColor getColor(TargetType type) {
        return switch (type) {
            case SHRIEKER -> trackShriekers.get() ? shriekerColor.get() : null;
            case ACTIVE_SHRIEKER -> trackShriekers.get() ? activeShriekerColor.get() : null;
            case DISABLED_SHRIEKER -> trackShriekers.get() ? disabledShriekerColor.get() : null;
            case SENSOR -> trackSensors.get() ? sensorColor.get() : null;
            case ACTIVE_SENSOR -> trackSensors.get() ? activeSensorColor.get() : null;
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

    private SettingColor withAlpha(SettingColor color, int alpha) {
        return new SettingColor(color.r, color.g, color.b, Math.min(255, Math.max(0, alpha)));
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // HUD API
    // ═══════════════════════════════════════════════════════════════════════════

    public List<CityAssistantHud.CityStat> getStats() {
        List<CityAssistantHud.CityStat> stats = new ArrayList<>();
        int activeShriekers = 0, idleShriekers = 0, disabledShriekers = 0;
        int activeSensors = 0, idleSensors = 0, chestsNearby = 0;

        for (TargetType type : targets.values()) {
            switch (type) {
                case ACTIVE_SHRIEKER -> activeShriekers++;
                case SHRIEKER -> idleShriekers++;
                case DISABLED_SHRIEKER -> disabledShriekers++;
                case ACTIVE_SENSOR -> activeSensors++;
                case SENSOR -> idleSensors++;
                case CONTAINER -> chestsNearby++;
            }
        }

        int wardensNearby = notifiedWardens.size();

        // Calculate Warden Despawn Timer
        int wardenTimer = 0;
        for (long spawnTime : wardenSpawnTimes.values()) {
            long elapsed = (System.currentTimeMillis() - spawnTime) / 1000;
            int remaining = (int) (60 - elapsed);
            if (remaining > wardenTimer) wardenTimer = remaining;
        }

        // Order MUST match the HUD's expected indices (0 to 8)
        stats.add(new CityAssistantHud.CityStat("Warden Timer", wardenTimer, new ItemStack(Items.CLOCK), wardenTimer > 0 ? CityAssistantHud.StatSeverity.Critical : CityAssistantHud.StatSeverity.Normal));
        stats.add(new CityAssistantHud.CityStat("Warden Spawns", totalWardenSpawns, new ItemStack(Items.SCULK_CATALYST), totalWardenSpawns > 0 ? CityAssistantHud.StatSeverity.Warning : CityAssistantHud.StatSeverity.Normal));
        stats.add(new CityAssistantHud.CityStat("Wardens Nearby", wardensNearby, new ItemStack(Items.WARDEN_SPAWN_EGG), wardensNearby > 0 ? CityAssistantHud.StatSeverity.Critical : CityAssistantHud.StatSeverity.Normal));
        stats.add(new CityAssistantHud.CityStat("Chests Nearby", chestsNearby, new ItemStack(Items.CHEST), CityAssistantHud.StatSeverity.Normal));
        stats.add(new CityAssistantHud.CityStat("Act Shrieks", activeShriekers, new ItemStack(Items.SCULK_SHRIEKER), activeShriekers > 0 ? CityAssistantHud.StatSeverity.Warning : CityAssistantHud.StatSeverity.Normal));
        stats.add(new CityAssistantHud.CityStat("Shriekers", idleShriekers, new ItemStack(Items.SCULK_SHRIEKER), CityAssistantHud.StatSeverity.Normal));
        stats.add(new CityAssistantHud.CityStat("Dis Shrieks", disabledShriekers, new ItemStack(Items.SCULK_SHRIEKER), CityAssistantHud.StatSeverity.Normal));
        stats.add(new CityAssistantHud.CityStat("Act Sensor", activeSensors, new ItemStack(Items.SCULK_SENSOR), activeSensors > 0 ? CityAssistantHud.StatSeverity.Warning : CityAssistantHud.StatSeverity.Normal));
        stats.add(new CityAssistantHud.CityStat("Sensors", idleSensors, new ItemStack(Items.SCULK_SENSOR), CityAssistantHud.StatSeverity.Normal));

        return stats;
    }
}
