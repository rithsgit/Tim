package com.example.addon.modules.exploration;

import com.example.addon.utils.GameTypes;
import com.example.addon.utils.GameApi;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.example.addon.modules.exploration.LandmarkAssistant.Kind;
import static meteordevelopment.meteorclient.MeteorClient.mc;
import com.example.addon.utils.StorageHighlights;
import com.example.addon.hud.ChambersAssistantHud;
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
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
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
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.breeze.Breeze;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.WindCharge;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.TrialSpawnerBlockEntity;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerState;
import net.minecraft.world.level.block.entity.vault.VaultBlockEntity;
import net.minecraft.world.level.block.entity.vault.VaultState;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class ChambersAssistant extends LandmarkTracker {

    public enum TargetType {
        TRIAL_SPAWNER,
        ACTIVE_TRIAL_SPAWNER,
        EJECTING_TRIAL_SPAWNER,
        OMINOUS_SPAWNER,
        ACTIVE_OMINOUS_SPAWNER,
        EJECTING_OMINOUS_SPAWNER,
        VAULT,
        EJECTING_VAULT,
        OMINOUS_VAULT,
        LOOT_POT,
        CONTAINER
    }

    public enum AlertSound {
        DRAGON_GROWL("Dragon Growl"),
        LEVEL_UP("Level Up"),
        RAVAGER_ROAR("Ravager Roar"),
        EXPERIENCE_ORB("Experience Orb"),
        BELL("Bell");

        private final String displayName;
        AlertSound(String displayName) { this.displayName = displayName; }
        @Override public String toString() { return displayName; }
    }

    private final Map<BlockPos, TargetType> targets = new ConcurrentHashMap<>();
    private final Set<BlockPos> notifiedPots = new HashSet<>();
    private final Set<BlockPos> notifiedActiveOminousSpawners = new HashSet<>();

    private final List<Breeze> breezeTargets = new ArrayList<>();
    private final List<WindCharge> windChargeTargets = new ArrayList<>();
    private final List<ItemFrame> itemFrameTargets = new ArrayList<>();
    private final List<ItemEntity> trialItemTargets = new ArrayList<>();

    private final Set<Integer> notifiedBreezes = new HashSet<>();
    private final Set<Integer> notifiedDroppedRewards = new HashSet<>();
    private int omenWarnTimer = 0;

    private int previousDrinkSlot = -1;
    private boolean hasAlertedForCurrentScreen = false;

    // SSVH Automation State
    private BlockPos pendingVaultPos = null;
    private int pendingVaultTicks = -1;
    private final Map<Long, Item> lastKnownVaultItems = new ConcurrentHashMap<>();
    private final Set<BlockPos> successfullyOpenedVaults = new HashSet<>();

    // --- MULTI-VERSION REGISTRY HELPERS (1.21.4 - 1.21.11) ---
    private static Item optItem(String path) {
        Identifier id = Identifier.withDefaultNamespace(path);
        return BuiltInRegistries.ITEM.containsKey(id) ? BuiltInRegistries.ITEM.getValue(id) : null;
    }

    private final SettingGroup sgGeneral = group("General");
    private final SettingGroup sgBlocks = group("Targets - Chambers");
    private final SettingGroup sgEntities = group("Targets - Entities");
    private final SettingGroup sgAutomation = group("Automation");

    private final Setting<Integer> range = sgGeneral.add(new IntSetting.Builder()
        .name(kind.id + "-range")
        .description("Detection range in chunks.")
        .defaultValue(16).min(1).max(128).sliderMin(1).sliderMax(64)
        .visible(this::local).build()
    );

    private final Setting<Integer> chamberYLevel = sgGeneral.add(new IntSetting.Builder()
        .name(kind.id + "-chamber-y-level")
        .description("Maximum Y level to scan. Trial Chambers can generate up to around Y = 40.")
        .defaultValue(40).min(-64).max(320).sliderMin(-64).sliderMax(100)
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

    private final Setting<Integer> beamWidth = sgGeneral.add(new IntSetting.Builder()
        .name(kind.id + "-beam-width")
        .description("Width of the beams for entities and anomalies.")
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
        .visible(() -> editing() && (effective(renderMode, owner.render) == RenderMode.PULSE)).build()
    );

    private final Setting<Integer> pulseMaxAlpha = sgGeneral.add(new IntSetting.Builder()
        .name(kind.id + "-pulse-max-alpha")
        .description("Peak alpha reached during the pulse.")
        .defaultValue(220).min(15).max(255).sliderMax(255)
        .visible(() -> editing() && (effective(renderMode, owner.render) == RenderMode.PULSE)).build()
    );

    private final Setting<Boolean> trackSpawners = sgBlocks.add(new BoolSetting.Builder()
        .name(kind.id + "-track-spawners").description("Highlight Trial Spawners (normal and ominous).").defaultValue(true)
        .visible(this::editing).build()
    );

    private final Setting<SettingColor> spawnerColor = sgBlocks.add(new ColorSetting.Builder()
        .name(kind.id + "-spawner-color").description("Color for idle Trial Spawners.").defaultValue(new SettingColor(255, 255, 255, 255))
        .visible(() -> editing() && (trackSpawners.get())).build()
    );

    private final Setting<SettingColor> activeSpawnerColor = sgBlocks.add(new ColorSetting.Builder()
        .name(kind.id + "-active-spawner-color").description("Color for Trial Spawners that are currently active.")
        .defaultValue(new SettingColor(255, 0, 0, 255))
        .visible(() -> editing() && (trackSpawners.get())).build()
    );

    private final Setting<SettingColor> ejectingSpawnerColor = sgBlocks.add(new ColorSetting.Builder()
        .name(kind.id + "-ejecting-spawner-color").description("Color for Trial Spawners that are ejecting rewards.")
        .defaultValue(new SettingColor(0, 255, 0, 255))
        .visible(() -> editing() && (trackSpawners.get())).build()
    );

    private final Setting<SettingColor> ominousSpawnerColor = sgBlocks.add(new ColorSetting.Builder()
        .name(kind.id + "-ominous-spawner-color").description("Color for idle Ominous Spawners.").defaultValue(new SettingColor(0, 180, 255, 255))
        .visible(() -> editing() && (trackSpawners.get())).build()
    );

    private final Setting<SettingColor> activeOminousSpawnerColor = sgBlocks.add(new ColorSetting.Builder()
        .name(kind.id + "-active-ominous-spawner-color").description("Color for Ominous Spawners that are currently active.")
        .defaultValue(new SettingColor(180, 0, 0, 255))
        .visible(() -> editing() && (trackSpawners.get())).build()
    );

    private final Setting<Boolean> trackVaults = sgBlocks.add(new BoolSetting.Builder()
        .name(kind.id + "-track-vaults").description("Highlight Vaults (normal and ominous).").defaultValue(true)
        .visible(this::editing).build()
    );

    private final Setting<SettingColor> vaultColor = sgBlocks.add(new ColorSetting.Builder()
        .name(kind.id + "-vault-color").description("Color for active/unlooted vaults.").defaultValue(new SettingColor(255, 215, 0, 255))
        .visible(() -> editing() && (trackVaults.get())).build()
    );

    private final Setting<SettingColor> ejectingVaultColor = sgBlocks.add(new ColorSetting.Builder()
        .name(kind.id + "-ejecting-vault-color").description("Color for vaults that are currently ejecting loot.")
        .defaultValue(new SettingColor(0, 255, 0, 255))
        .visible(() -> editing() && (trackVaults.get())).build()
    );

    private final Setting<SettingColor> ominousVaultColor = sgBlocks.add(new ColorSetting.Builder()
        .name(kind.id + "-ominous-vault-color").description("Color for Ominous Vaults.").defaultValue(new SettingColor(180, 0, 255, 255))
        .visible(() -> editing() && (trackVaults.get())).build()
    );

    private final Setting<Boolean> trackContainers = sgBlocks.add(new BoolSetting.Builder()
        .name(kind.id + "-track-containers").description("Highlight standard chests, barrels, and dispensers.").defaultValue(true)
        .visible(this::editing).build()
    );

    private final Setting<SettingColor> containerColor = sgBlocks.add(new ColorSetting.Builder()
        .name(kind.id + "-container-color").description("Color for standard chests, barrels, and dispensers.")
        .defaultValue(new SettingColor(0, 0, 255, 255))
        .visible(() -> editing() && (trackContainers.get())).build()
    );

    private final Setting<List<Item>> containerWhitelist = sgBlocks.add(new ItemListSetting.Builder()
        .name(kind.id + "-container-whitelist")
        .description("Items to alert you about when opening Chests/Barrels/Dispensers.")
        .defaultValue(List.of(
            Items.NETHERITE_BLOCK, Items.NETHERITE_INGOT, Items.DIAMOND,
            Items.DIAMOND_SWORD, Items.DIAMOND_PICKAXE, Items.DIAMOND_AXE, Items.DIAMOND_SHOVEL, Items.DIAMOND_HOE,
            Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS,
            Items.ENDER_CHEST, Items.ENCHANTED_GOLDEN_APPLE, Items.ELYTRA, Items.MACE, Items.OMINOUS_BOTTLE,
            Items.NETHERITE_SWORD, Items.NETHERITE_PICKAXE, Items.NETHERITE_AXE, Items.NETHERITE_SHOVEL, Items.NETHERITE_HOE,
            Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS,
            Items.SHULKER_BOX, GameTypes.WHITE_SHULKER_BOX, GameTypes.ORANGE_SHULKER_BOX, GameTypes.MAGENTA_SHULKER_BOX,
            GameTypes.LIGHT_BLUE_SHULKER_BOX, GameTypes.YELLOW_SHULKER_BOX, GameTypes.LIME_SHULKER_BOX, GameTypes.PINK_SHULKER_BOX,
            GameTypes.GRAY_SHULKER_BOX, GameTypes.LIGHT_GRAY_SHULKER_BOX, GameTypes.CYAN_SHULKER_BOX, GameTypes.PURPLE_SHULKER_BOX,
            GameTypes.BLUE_SHULKER_BOX, GameTypes.BROWN_SHULKER_BOX, GameTypes.GREEN_SHULKER_BOX, GameTypes.RED_SHULKER_BOX,
            GameTypes.BLACK_SHULKER_BOX,
            Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE,
            Items.SENTRY_ARMOR_TRIM_SMITHING_TEMPLATE, Items.VEX_ARMOR_TRIM_SMITHING_TEMPLATE, Items.SILENCE_ARMOR_TRIM_SMITHING_TEMPLATE,
            Items.WAYFINDER_ARMOR_TRIM_SMITHING_TEMPLATE, Items.RAISER_ARMOR_TRIM_SMITHING_TEMPLATE, Items.SHAPER_ARMOR_TRIM_SMITHING_TEMPLATE,
            Items.HOST_ARMOR_TRIM_SMITHING_TEMPLATE, Items.WARD_ARMOR_TRIM_SMITHING_TEMPLATE, Items.SPIRE_ARMOR_TRIM_SMITHING_TEMPLATE,
            Items.COAST_ARMOR_TRIM_SMITHING_TEMPLATE, Items.DUNE_ARMOR_TRIM_SMITHING_TEMPLATE, Items.WILD_ARMOR_TRIM_SMITHING_TEMPLATE,
            Items.EYE_ARMOR_TRIM_SMITHING_TEMPLATE, Items.RIB_ARMOR_TRIM_SMITHING_TEMPLATE, Items.SNOUT_ARMOR_TRIM_SMITHING_TEMPLATE,
            Items.TIDE_ARMOR_TRIM_SMITHING_TEMPLATE, Items.BOLT_ARMOR_TRIM_SMITHING_TEMPLATE, Items.FLOW_ARMOR_TRIM_SMITHING_TEMPLATE
        ))
        .visible(this::editing).build()
    );

    private final Setting<List<Item>> potWhitelist = sgBlocks.add(new ItemListSetting.Builder()
        .name(kind.id + "-pot-whitelist")
        .description("Items to search for inside Decorated Pots.")
        .defaultValue(List.of(
            Items.DIAMOND, Items.EMERALD, Items.ENCHANTED_GOLDEN_APPLE, Items.GOLDEN_APPLE,
            Items.ENDER_PEARL, Items.TRIAL_KEY, Items.OMINOUS_TRIAL_KEY, Items.EXPERIENCE_BOTTLE, Items.OMINOUS_BOTTLE,
            Items.IRON_INGOT, Items.GOLD_INGOT, Items.DIAMOND_PICKAXE, Items.DIAMOND_AXE,
            Items.MUSIC_DISC_5, Items.MUSIC_DISC_RELIC,
            Items.BOLT_ARMOR_TRIM_SMITHING_TEMPLATE, Items.FLOW_ARMOR_TRIM_SMITHING_TEMPLATE,
            Items.ENDER_CHEST
        ))
        .visible(this::editing).build()
    );

    private final Setting<SettingColor> lootPotColor = sgBlocks.add(new ColorSetting.Builder()
        .name(kind.id + "-loot-pot-color")
        .description("Color for pots containing whitelisted items.")
        .defaultValue(new SettingColor(0, 255, 255, 255))
        .visible(this::editing).build()
    );

    private final Setting<Boolean> trackBreezes = sgEntities.add(new BoolSetting.Builder()
        .name(kind.id + "-track-breezes").description("Highlights Breezes and Wind Charge projectiles.").defaultValue(true)
        .visible(this::editing).build()
    );

    private final Setting<SettingColor> breezeColor = sgEntities.add(new ColorSetting.Builder()
        .name(kind.id + "-breeze-color").description("Color for Breezes and Wind Charges.").defaultValue(new SettingColor(255, 255, 255, 255))
        .visible(() -> editing() && (trackBreezes.get())).build()
    );

    private final Setting<Boolean> trackOminousItemFrames = sgEntities.add(new BoolSetting.Builder()
        .name(kind.id + "-track-item-frames").description("Highlights invisible Ominous Item Frames holding items.").defaultValue(true)
        .visible(this::editing).build()
    );

    private final Setting<SettingColor> itemFrameColor = sgEntities.add(new ColorSetting.Builder()
        .name(kind.id + "-item-frame-color").description("Color for invisible Item Frames.").defaultValue(new SettingColor(255, 0, 255, 255))
        .visible(() -> editing() && (trackOminousItemFrames.get())).build()
    );

    private final Setting<Boolean> trackTrialItems = sgEntities.add(new BoolSetting.Builder()
        .name(kind.id + "-track-keys-and-bottles").description("Highlights dropped Trial Keys and Ominous Bottles.").defaultValue(true)
        .visible(this::editing).build()
    );

    private final Setting<SettingColor> trialItemColor = sgEntities.add(new ColorSetting.Builder()
        .name(kind.id + "-trial-item-color").description("Color for dropped Trial Keys and Ominous Bottles.")
        .defaultValue(new SettingColor(255, 255, 0, 255))
        .visible(() -> editing() && (trackTrialItems.get())).build()
    );

    private final Setting<Boolean> autoOpenVaults = sgAutomation.add(new BoolSetting.Builder()
        .name(kind.id + "-auto-open-vaults")
        .description("Automatically opens Vaults when you have a Trial Key.")
        .defaultValue(false)
        .visible(this::editing).build()
    );

    private final Setting<List<Item>> vaultTriggerItems = sgAutomation.add(new ItemListSetting.Builder()
        .name(kind.id + "-vault-trigger-items")
        .description("Items required inside the vault to trigger automatic opening, such as a Heavy Core.")
        .defaultValue(com.example.addon.utils.ItemLists.withoutMissingItems(
            Items.HEAVY_CORE,
            optItem("diamond_spear"), // 1.21.11+ (idles safely on 1.21.4)
            optItem("netherite_spear") // 1.21.11+ (idles safely on 1.21.4)
        ))
        .visible(() -> editing() && (autoOpenVaults.get()))
        .build()
    );

    private final Setting<Double> vaultOpenRange = sgAutomation.add(new DoubleSetting.Builder()
        .name(kind.id + "-vault-open-range")
        .description("Search radius for automated vault opening.")
        .defaultValue(5.0).min(1.0).max(10.0).sliderMin(1.0).sliderMax(10.0)
        .visible(() -> editing() && (autoOpenVaults.get()))
        .build()
    );

    private final Setting<Integer> vaultOpenDelay = sgAutomation.add(new IntSetting.Builder()
        .name(kind.id + "-vault-open-delay")
        .description("Ticks to wait before opening a matched vault.")
        .defaultValue(0).min(0).max(200).sliderMin(0).sliderMax(100)
        .visible(() -> editing() && (autoOpenVaults.get()))
        .build()
    );

    private final Setting<Boolean> vaultChatNotify = sgAutomation.add(new BoolSetting.Builder()
        .name(kind.id + "-vault-chat-notify")
        .description("Notify about rotating vault display items in chat.")
        .defaultValue(true)
        .visible(() -> editing() && (autoOpenVaults.get()))
        .build()
    );

    private final Setting<Boolean> autoDrinkOminous = sgAutomation.add(new BoolSetting.Builder()
        .name(kind.id + "-auto-drink-ominous")
        .description("Automatically drinks an Ominous Bottle when near a Trial Spawner to trigger Ominous state.")
        .defaultValue(false)
        .visible(this::editing).build()
    );

    private final Setting<Boolean> enableAlerts = sgAutomation.add(new BoolSetting.Builder()
        .name(kind.id + "-alerts")
        .description("Master toggle for audio cues, reward announcements, and omen effect warnings.")
        .defaultValue(true)
        .visible(this::local).build()
    );

    private final Setting<AlertSound> alertSound = sgAutomation.add(new EnumSetting.Builder<AlertSound>()
        .name(kind.id + "-alert-sound")
        .description("Which sound to play for module alerts.")
        .defaultValue(AlertSound.DRAGON_GROWL)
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

    private final Setting<Boolean> alertOnLootPot = sgAutomation.add(new BoolSetting.Builder()
        .name(kind.id + "-alert-on-loot-pot")
        .description("Plays a sound and warns you when a pot containing whitelisted loot is found.")
        .defaultValue(true)
        .visible(this::editing).build()
    );

    ChambersAssistant(LandmarkAssistant owner) { super(owner, Kind.Chambers); }

    @Override
    public void onActivate() {
        targets.clear();
        visited.clear();
        notifiedPots.clear();
        notifiedActiveOminousSpawners.clear();
        notifiedDroppedRewards.clear();
        breezeTargets.clear();
        windChargeTargets.clear();
        itemFrameTargets.clear();
        trialItemTargets.clear();
        notifiedBreezes.clear();
        omenWarnTimer = 0;
        previousDrinkSlot = -1;
        hasAlertedForCurrentScreen = false;
        pendingVaultPos = null;
        pendingVaultTicks = -1;
        lastKnownVaultItems.clear();
        successfullyOpenedVaults.clear();
        GlowingRegistry.clear(ChambersAssistant.class);
    }

    @Override
    public void onDeactivate() {
        stopDrinking();
        GlowingRegistry.clear(ChambersAssistant.class);
        targets.clear();
        pendingVaultPos = null;
        pendingVaultTicks = -1;
        lastKnownVaultItems.clear();
        successfullyOpenedVaults.clear();
    }

    @Override
    void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) return;
        checkOmenEffects();
        checkOpenedContainerLoot();
        updateOminousDrink();
        updateVaultAutomation();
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
            if (type == TargetType.CONTAINER) StorageHighlights.INSTANCE.highlight(pos, renderBox, StorageHighlights.GENERAL, "ChambersAssistant", draw);
            else draw.accept(renderBox);
        }

        for (BlockPos pos : toRemove) {
            targets.remove(pos);
            notifiedPots.remove(pos);
            notifiedActiveOminousSpawners.remove(pos);
        }

        renderEntity(event, isSpectral, isPulse, trackBreezes.get(), false, breezeTargets, breezeColor.get());
        renderEntity(event, isSpectral, isPulse, trackBreezes.get(), true, windChargeTargets, breezeColor.get());
        renderEntity(event, isSpectral, isPulse, trackOminousItemFrames.get(), true, itemFrameTargets, itemFrameColor.get());
        renderEntity(event, isSpectral, isPulse, trackTrialItems.get(), true, trialItemTargets, trialItemColor.get());
    }

    private void updateDynamicStates() {
        if (mc.level == null || mc.player == null) return;

        for (BlockPos pos : new HashSet<>(targets.keySet())) {
            if (!mc.level.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) continue;

            BlockState state = mc.level.getBlockState(pos);
            Block block = state.getBlock();

            if (block == Blocks.TRIAL_SPAWNER) {
                boolean isOminous = state.getValue(BlockStateProperties.OMINOUS);
                TrialSpawnerState spawnerState = state.getValue(BlockStateProperties.TRIAL_SPAWNER_STATE);
                TargetType currentType = targets.get(pos);
                TargetType newType;

                if (spawnerState == TrialSpawnerState.EJECTING_REWARD) {
                    newType = isOminous ? TargetType.EJECTING_OMINOUS_SPAWNER : TargetType.EJECTING_TRIAL_SPAWNER;
                } else if (spawnerState == TrialSpawnerState.ACTIVE) {
                    newType = isOminous ? TargetType.ACTIVE_OMINOUS_SPAWNER : TargetType.ACTIVE_TRIAL_SPAWNER;
                } else {
                    newType = isOminous ? TargetType.OMINOUS_SPAWNER : TargetType.TRIAL_SPAWNER;
                }

                if (currentType != newType) {
                    targets.put(pos, newType);

                    if (newType == TargetType.ACTIVE_OMINOUS_SPAWNER && effective(enableAlerts, owner.alerts) && notifiedActiveOminousSpawners.add(pos)) {
                        info("§cOminous Spawner Activated!");
                        playAlert();
                    } else if (newType == TargetType.EJECTING_TRIAL_SPAWNER || newType == TargetType.EJECTING_OMINOUS_SPAWNER) {
                        if (effective(enableAlerts, owner.alerts)) {
                            info("§eTrial Spawner is ejecting rewards!");
                            playAlert();
                        }
                    }
                }
            } else if (block == Blocks.VAULT) {
                boolean isOminous = state.getValue(BlockStateProperties.OMINOUS);
                VaultState vState = state.getValue(BlockStateProperties.VAULT_STATE);
                TargetType currentType = targets.get(pos);
                TargetType newType;

                if (vState == VaultState.EJECTING) {
                    newType = TargetType.EJECTING_VAULT;
                } else {
                    newType = isOminous ? TargetType.OMINOUS_VAULT : TargetType.VAULT;
                }

                if (currentType != newType) {
                    targets.put(pos, newType);
                    if (newType == TargetType.EJECTING_VAULT && effective(enableAlerts, owner.alerts)) {
                        info("§aVault is ejecting loot!");
                        playAlert();
                    }
                }
            }
        }
    }

    private void updateVaultAutomation() {
        if (!autoOpenVaults.get() || !LandmarkScan.inGame()) {
            resetVaultPending();
            return;
        }

        if (vaultChatNotify.get() && effective(enableAlerts, owner.alerts)) {
            scanVaultDisplays();
        }

        if (pendingVaultPos != null) {
            if (!isVaultTargetValid(pendingVaultPos)) { resetVaultPending(); return; }
            if (--pendingVaultTicks > 0) return;
            executeVaultOpen(pendingVaultPos);
            resetVaultPending();
            return;
        }

        for (Map.Entry<BlockPos, TargetType> entry : targets.entrySet()) {
            BlockPos pos = entry.getKey();
            TargetType type = entry.getValue();

            if (type == TargetType.VAULT || type == TargetType.OMINOUS_VAULT) {
                // Ignore vaults that have already been successfully opened by this module
                if (successfullyOpenedVaults.contains(pos) || !isVaultTargetValid(pos)) continue;

                ItemStack display = getVaultDisplayItem(pos);
                if (display == null || !vaultTriggerItems.get().contains(display.getItem())) continue;

                if (vaultOpenDelay.get() <= 0) {
                    executeVaultOpen(pos);
                } else {
                    pendingVaultPos = pos;
                    pendingVaultTicks = vaultOpenDelay.get();
                }
                break;
            }
        }
    }

    private void resetVaultPending() {
        pendingVaultPos = null;
        pendingVaultTicks = -1;
    }

    private boolean isVaultTargetValid(BlockPos pos) {
        BlockState state = mc.level.getBlockState(pos);
        if (state.getBlock() != Blocks.VAULT) return false;
        if (state.getValue(BlockStateProperties.VAULT_STATE) != VaultState.ACTIVE) return false;
        if (Vec3.atCenterOf(pos).distanceTo(mc.player.getEyePosition()) > vaultOpenRange.get()) return false;
        return mc.level.getBlockEntity(pos) instanceof VaultBlockEntity;
    }

    private ItemStack getVaultDisplayItem(BlockPos pos) {
        BlockEntity be = mc.level.getBlockEntity(pos);
        if (!(be instanceof VaultBlockEntity vault)) return null;
        ItemStack display = vault.getSharedData().getDisplayItem();
        return display.isEmpty() ? null : display;
    }

    private void scanVaultDisplays() {
        for (Map.Entry<BlockPos, TargetType> entry : targets.entrySet()) {
            BlockPos pos = entry.getKey();
            if (entry.getValue() != TargetType.VAULT && entry.getValue() != TargetType.OMINOUS_VAULT) continue;

            if (successfullyOpenedVaults.contains(pos) || !isVaultTargetValid(pos)) continue;

            ItemStack display = getVaultDisplayItem(pos);
            long key = pos.asLong();

            if (display == null) { lastKnownVaultItems.remove(key); continue; }

            Item current = display.getItem();
            if (current == lastKnownVaultItems.get(key)) continue;

            lastKnownVaultItems.put(key, current);
            boolean isTrigger = vaultTriggerItems.get().contains(current);

            StringBuilder msg = new StringBuilder("§7[Vault Display] " + display.getHoverName().getString());
            if (isTrigger) {
                msg.append(" §a[MATCH - Triggering Opening]");
                info(msg.toString());
                playAlert();
            } else {
                msg.append(" §8[Waiting for Whitelist Match]");
                info(msg.toString());
            }
        }
    }

    private void executeVaultOpen(BlockPos pos) {
        ItemStack display = getVaultDisplayItem(pos);
        if (display == null || !vaultTriggerItems.get().contains(display.getItem())) return;
        Item keyItem = mc.level.getBlockState(pos).getValue(BlockStateProperties.OMINOUS) ? Items.OMINOUS_TRIAL_KEY : Items.TRIAL_KEY;
        FindItemResult key = InvUtils.findInHotbar(keyItem);
        if (!key.found() || !owner.claimInteraction()) return;

        Rotations.rotate(Rotations.getYaw(pos), Rotations.getPitch(pos), () -> {
            if (!isActive() || !autoOpenVaults.get() || !LandmarkScan.inGame() || mc.player == null || !isVaultTargetValid(pos)) return;
            if (!InvUtils.swap(key.slot(), true)) return;
            try {
                BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
                mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
                GameApi.swing(mc.player, InteractionHand.MAIN_HAND);
                successfullyOpenedVaults.add(pos);
            } finally {
                InvUtils.swapBack();
            }
        });
    }

    private void updateScanningLogic() {
        BlockPos playerPos = mc.player.blockPosition();

        cleanupDistantTargets(playerPos);
        GlowingRegistry.clear(ChambersAssistant.class);
        scanBreezes();
        scanWindCharges();
        scanOminousItemFrames();
        scanTrialItems();
        scanDroppedRewards();
        pruneBlockTargets();
    }

    private void scanDroppedRewards() {
        if (!effective(enableAlerts, owner.alerts)) return;
        int blockRange = scanRange() * 16;
        AABB searchBox = new AABB(mc.player.blockPosition()).inflate(blockRange);
        Set<Integer> currentIds = new HashSet<>();

        for (ItemEntity item : mc.level.getEntitiesOfClass(ItemEntity.class, searchBox, e -> true)) {
            currentIds.add(item.getId());
            if (notifiedDroppedRewards.add(item.getId())) {
                for (Map.Entry<BlockPos, TargetType> entry : targets.entrySet()) {
                    TargetType type = entry.getValue();
                    if (type == TargetType.EJECTING_TRIAL_SPAWNER || type == TargetType.EJECTING_OMINOUS_SPAWNER || type == TargetType.EJECTING_VAULT) {
                        if (entry.getKey().closerToCenterThan(com.example.addon.utils.MinecraftCompat.position(item), 2.0)) {
                            info("§bReward Ejected: §e" + item.getItem().getHoverName().getString() + "§b!");
                            playAlert();
                            break;
                        }
                    }
                }
            }
        }
        notifiedDroppedRewards.retainAll(currentIds);
    }

    private void scanBreezes() {
        breezeTargets.clear();
        if (!trackBreezes.get()) return;

        int blockRange = scanRange() * 16;
        AABB searchBox = new AABB(mc.player.blockPosition()).inflate(blockRange);
        Set<Integer> currentIds = new HashSet<>();

        for (Breeze breeze : mc.level.getEntitiesOfClass(Breeze.class, searchBox, e -> true)) {
            breezeTargets.add(breeze);
            currentIds.add(breeze.getId());

            if (effective(renderMode, owner.render) == RenderMode.SPECTRAL) {
                GlowingRegistry.add(ChambersAssistant.class, breeze.getId(), toArgb(breezeColor.get()));
            } else {
                GlowingRegistry.remove(ChambersAssistant.class, breeze.getId());
            }

            if (notifiedBreezes.add(breeze.getId())) {
                info("Breeze Detected!");
                playAlert();
            }
        }
        notifiedBreezes.retainAll(currentIds);
    }

    private void scanWindCharges() {
        windChargeTargets.clear();
        if (!trackBreezes.get()) return;

        int blockRange = scanRange() * 16;
        AABB searchBox = new AABB(mc.player.blockPosition()).inflate(blockRange);

        for (WindCharge charge : mc.level.getEntitiesOfClass(WindCharge.class, searchBox, e -> true)) {
            windChargeTargets.add(charge);
            if (effective(renderMode, owner.render) == RenderMode.SPECTRAL) {
                GlowingRegistry.add(ChambersAssistant.class, charge.getId(), toArgb(breezeColor.get()));
            }
        }
    }

    private void scanOminousItemFrames() {
        itemFrameTargets.clear();
        if (!trackOminousItemFrames.get()) return;

        int blockRange = scanRange() * 16;
        AABB searchBox = new AABB(mc.player.blockPosition()).inflate(blockRange);

        for (ItemFrame frame : mc.level.getEntitiesOfClass(ItemFrame.class, searchBox, e -> true)) {
            if (frame.isInvisible() && !frame.getItem().isEmpty()) {
                itemFrameTargets.add(frame);
                if (effective(renderMode, owner.render) == RenderMode.SPECTRAL) {
                    GlowingRegistry.add(ChambersAssistant.class, frame.getId(), toArgb(itemFrameColor.get()));
                }
            }
        }
    }

    private void scanTrialItems() {
        trialItemTargets.clear();
        if (!trackTrialItems.get()) return;

        int blockRange = scanRange() * 16;
        AABB searchBox = new AABB(mc.player.blockPosition()).inflate(blockRange);

        for (ItemEntity item : mc.level.getEntitiesOfClass(ItemEntity.class, searchBox, e -> true)) {
            Item stackItem = item.getItem().getItem();
            if (stackItem == Items.TRIAL_KEY || stackItem == Items.OMINOUS_TRIAL_KEY || stackItem == Items.OMINOUS_BOTTLE) {
                trialItemTargets.add(item);
                if (effective(renderMode, owner.render) == RenderMode.SPECTRAL) {
                    GlowingRegistry.add(ChambersAssistant.class, item.getId(), toArgb(trialItemColor.get()));
                }
            }
        }
    }

    @Override void collect(LandmarkFindings findings) {
        targets.forEach((pos, type) -> {
            if (getColor(type) != null) report(findings, pos, type.name(), type != TargetType.CONTAINER && type != TargetType.LOOT_POT);
        });
        if (trackBreezes.get()) {
            entities(findings, breezeTargets, "Breeze", true);
            entities(findings, windChargeTargets, "Wind Charge", false);
        }
        if (trackOminousItemFrames.get()) entities(findings, itemFrameTargets, "Frame", false);
        if (trackTrialItems.get()) entities(findings, trialItemTargets, "Trial Item", false);
    }

    @Override int scanRange() { return effective(range, owner.range); }

    @Override void scanBlock(BlockEntity be) {
        int maxY = chamberYLevel.get();

        BlockPos pos = be.getBlockPos();
        if (pos.getY() > maxY) return;

        BlockState state = mc.level.getBlockState(pos);

        if (be instanceof TrialSpawnerBlockEntity) {
            boolean isOminous = state.getValue(BlockStateProperties.OMINOUS);
            TrialSpawnerState spawnerState = state.getValue(BlockStateProperties.TRIAL_SPAWNER_STATE);

            if (spawnerState == TrialSpawnerState.EJECTING_REWARD) {
                targets.put(pos, isOminous ? TargetType.EJECTING_OMINOUS_SPAWNER : TargetType.EJECTING_TRIAL_SPAWNER);
            } else if (spawnerState == TrialSpawnerState.ACTIVE) {
                targets.put(pos, isOminous ? TargetType.ACTIVE_OMINOUS_SPAWNER : TargetType.ACTIVE_TRIAL_SPAWNER);
            } else {
                targets.put(pos, isOminous ? TargetType.OMINOUS_SPAWNER : TargetType.TRIAL_SPAWNER);
            }
        }
        else if (be instanceof VaultBlockEntity) {
            boolean isOminous = state.getValue(BlockStateProperties.OMINOUS);
            VaultState vState = state.getValue(BlockStateProperties.VAULT_STATE);

            if (vState == VaultState.EJECTING) {
                targets.put(pos, TargetType.EJECTING_VAULT);
            } else {
                targets.put(pos, isOminous ? TargetType.OMINOUS_VAULT : TargetType.VAULT);
            }
        }
        else if (be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity || be instanceof DispenserBlockEntity) {
            targets.put(pos, TargetType.CONTAINER);
        }
        else if (be instanceof DecoratedPotBlockEntity pot) {
            if (!potWhitelist.get().isEmpty()) {
                ItemStack potItem = pot.getTheItem();
                if (!potItem.isEmpty() && potWhitelist.get().contains(potItem.getItem())) {
                    targets.put(pos, TargetType.LOOT_POT);

                    if (notifiedPots.add(pos)) {
                        if (alertOnLootPot.get()) {
                            info("§bLoot Pot detected containing: §e" + potItem.getHoverName().getString() + "§b!");
                            playAlert();
                        }
                    }
                }
            }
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
                        info("§cRare loot found in container: §e" + stack.getHoverName().getString() + "§c!");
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

    private void updateOminousDrink() {
        if (!autoDrinkOminous.get()) {
            stopDrinking();
            return;
        }

        boolean hasOmen = mc.player.hasEffect(MobEffects.BAD_OMEN) || mc.player.hasEffect(MobEffects.TRIAL_OMEN);
        boolean hasNearbySpawner = targets.entrySet().stream()
            .anyMatch(e -> e.getValue() == TargetType.TRIAL_SPAWNER && e.getKey().closerToCenterThan(com.example.addon.utils.MinecraftCompat.position(mc.player), 8.0));

        if (!hasOmen && hasNearbySpawner && GameApi.screen(mc) == null) {
            int bottleSlot = findOminousBottle();
            if (bottleSlot != -1 && owner.claimInteraction()) {
                if (previousDrinkSlot == -1) previousDrinkSlot = com.example.addon.utils.MinecraftCompat.selectedSlot(mc.player.getInventory());
                mc.player.getInventory().setSelectedSlot(bottleSlot);
                mc.options.keyUse.setDown(true);
                return;
            }
        }
        stopDrinking();
    }

    private void stopDrinking() {
        if (previousDrinkSlot == -1) return;
        mc.options.keyUse.setDown(false);
        if (mc.player != null) mc.player.getInventory().setSelectedSlot(previousDrinkSlot);
        previousDrinkSlot = -1;
    }

    private int findOminousBottle() {
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getItem(i).is(Items.OMINOUS_BOTTLE)) return i;
        }
        return -1;
    }

    private void checkOmenEffects() {
        if (!effective(enableAlerts, owner.alerts)) return;

        if (omenWarnTimer > 0) {
            omenWarnTimer--;
            return;
        }

        boolean hasBadOmen = mc.player.hasEffect(MobEffects.BAD_OMEN);
        boolean hasTrialOmen = mc.player.hasEffect(MobEffects.TRIAL_OMEN);

        if (hasTrialOmen) {
            warning("You have the Trial Omen effect! Ominous Spawners are active.");
            playAlert();
            omenWarnTimer = 200;
        } else if (hasBadOmen) {
            info("You have Bad Omen. Approaching a Trial Spawner will trigger an Ominous state.");
            playAlert();
            omenWarnTimer = 200;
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
            default -> SoundEvents.ENDER_DRAGON_GROWL;
        };
        mc.player.playSound(sound, effective(alertVolume, owner.volume).floatValue(), 1.0f);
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

    private boolean validateBlockType(Block block, TargetType type) {
        return switch (type) {
            case TRIAL_SPAWNER, ACTIVE_TRIAL_SPAWNER, EJECTING_TRIAL_SPAWNER, OMINOUS_SPAWNER, ACTIVE_OMINOUS_SPAWNER, EJECTING_OMINOUS_SPAWNER -> block == Blocks.TRIAL_SPAWNER;
            case VAULT, EJECTING_VAULT, OMINOUS_VAULT -> block == Blocks.VAULT;
            case LOOT_POT -> block == Blocks.DECORATED_POT;
            case CONTAINER -> block == Blocks.CHEST || block == Blocks.TRAPPED_CHEST || block == Blocks.BARREL || block == Blocks.DISPENSER || block == Blocks.DROPPER;
        };
    }

    private SettingColor getColor(TargetType type) {
        return switch (type) {
            case TRIAL_SPAWNER -> trackSpawners.get() ? spawnerColor.get() : null;
            case ACTIVE_TRIAL_SPAWNER -> trackSpawners.get() ? activeSpawnerColor.get() : null;
            case EJECTING_TRIAL_SPAWNER -> trackSpawners.get() ? ejectingSpawnerColor.get() : null;
            case OMINOUS_SPAWNER -> trackSpawners.get() ? ominousSpawnerColor.get() : null;
            case ACTIVE_OMINOUS_SPAWNER -> trackSpawners.get() ? activeOminousSpawnerColor.get() : null;
            case EJECTING_OMINOUS_SPAWNER -> trackSpawners.get() ? ejectingSpawnerColor.get() : null;
            case VAULT -> trackVaults.get() ? vaultColor.get() : null;
            case EJECTING_VAULT -> trackVaults.get() ? ejectingVaultColor.get() : null;
            case OMINOUS_VAULT -> trackVaults.get() ? ominousVaultColor.get() : null;
            case LOOT_POT -> lootPotColor.get();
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
            notifiedPots.remove(pos);
            notifiedActiveOminousSpawners.remove(pos);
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
                notifiedPots.remove(pos);
                notifiedActiveOminousSpawners.remove(pos);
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

    public record ChamberStat(String name, int count, ItemStack icon, ChambersAssistantHud.StatSeverity severity) {}

    public List<ChambersAssistantHud.ChamberStat> getStats() {
        List<ChambersAssistantHud.ChamberStat> stats = new ArrayList<>();
        int normalSpawners = 0, ominousSpawners = 0, normalVaults = 0, ominousVaults = 0, lootPots = 0, containers = 0;

        for (TargetType type : targets.values()) {
            switch (type) {
                case TRIAL_SPAWNER, ACTIVE_TRIAL_SPAWNER, EJECTING_TRIAL_SPAWNER -> normalSpawners++;
                case ACTIVE_OMINOUS_SPAWNER, EJECTING_OMINOUS_SPAWNER, OMINOUS_SPAWNER -> ominousSpawners++;
                case VAULT, EJECTING_VAULT -> normalVaults++;
                case OMINOUS_VAULT -> ominousVaults++;
                case LOOT_POT -> lootPots++;
                case CONTAINER -> containers++;
            }
        }

        stats.add(new ChambersAssistantHud.ChamberStat("Spawners", normalSpawners, new ItemStack(Items.TRIAL_SPAWNER), ChambersAssistantHud.StatSeverity.Normal));
        stats.add(new ChambersAssistantHud.ChamberStat("Ominous", ominousSpawners, new ItemStack(Items.TRIAL_SPAWNER), ominousSpawners > 0 ? ChambersAssistantHud.StatSeverity.Warning : ChambersAssistantHud.StatSeverity.Normal));
        stats.add(new ChambersAssistantHud.ChamberStat("Vaults", normalVaults, new ItemStack(Items.VAULT), ChambersAssistantHud.StatSeverity.Normal));
        stats.add(new ChambersAssistantHud.ChamberStat("Ominous V", ominousVaults, new ItemStack(Items.VAULT), ChambersAssistantHud.StatSeverity.Normal));
        stats.add(new ChambersAssistantHud.ChamberStat("Pots", lootPots, new ItemStack(Items.DECORATED_POT), ChambersAssistantHud.StatSeverity.Normal));
        stats.add(new ChambersAssistantHud.ChamberStat("Chests", containers, new ItemStack(Items.CHEST), ChambersAssistantHud.StatSeverity.Normal));
        stats.add(new ChambersAssistantHud.ChamberStat("Breezes", breezeTargets.size(), new ItemStack(Items.WIND_CHARGE), breezeTargets.size() > 0 ? ChambersAssistantHud.StatSeverity.Warning : ChambersAssistantHud.StatSeverity.Normal));
        stats.add(new ChambersAssistantHud.ChamberStat("Keys", trialItemTargets.size(), new ItemStack(Items.TRIAL_KEY), ChambersAssistantHud.StatSeverity.Normal));

        return stats;
    }
}
