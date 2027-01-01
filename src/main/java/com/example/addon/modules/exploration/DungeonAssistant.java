package com.example.addon.modules.exploration;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.example.addon.Tim;
import com.example.addon.utils.StorageHighlights;
import com.example.addon.render.RenderCompat;
import com.example.addon.utils.GlowingRegistry;
import com.example.addon.utils.exploration.DungeonActivity;
import com.example.addon.utils.exploration.DungeonActivity.Cell;
import com.example.addon.utils.exploration.DungeonActivity.Point;
import com.example.addon.utils.exploration.DungeonActivity.Room;
import com.example.addon.utils.exploration.DungeonActivity.Span;
import com.example.addon.utils.exploration.DungeonActivityTracker;

import meteordevelopment.meteorclient.events.entity.player.BreakBlockEvent;
import meteordevelopment.meteorclient.events.entity.player.PlaceBlockEvent;
import meteordevelopment.meteorclient.events.game.OpenScreenEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BlockListSetting;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.ItemListSetting;
import meteordevelopment.meteorclient.settings.KeybindSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import net.minecraft.registry.Registries;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtInt;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.misc.Keybind;
import meteordevelopment.meteorclient.utils.player.Rotations;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.block.AbstractRailBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ExperienceOrbEntity;
import net.minecraft.entity.mob.EndermiteEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.vehicle.ChestMinecartEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.fluid.Fluids;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Direction.Axis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;

public class DungeonAssistant extends Module {

    // ═══════════════════════════════════════════════════════════════════════════
    // Enums
    // ═══════════════════════════════════════════════════════════════════════════

    public enum TargetType {
        SPAWNER,
        CHEST,
        CHEST_MINECART,
        MISROTATED_CHEST_MINECART,
        DISPLACED_CHEST_MINECART,
        CUSTOM_BLOCK,
        MISROTATED_DEEPSLATE,
        LOW_Y_STONE_DIRT
    }

    public enum RenderMode {
        GLOW,
        SPECTRAL,
        PULSE
    }

    public enum ChestBeamMode {
        NONE,
        NEAREST,
        ALL
    }

    public enum BeamStyle {
        BOX,
        GUARDIAN
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Constants
    // ═══════════════════════════════════════════════════════════════════════════

    private static final int DIMENSION_CHANGE_COOLDOWN_TICKS = 40;
    private static final int INTERACT_TIMEOUT_TICKS          = 20;
    private static final int SILENT_SLOT_READ_MAX_RETRIES    = 5;

    // ═══════════════════════════════════════════════════════════════════════════
    // State
    // ═══════════════════════════════════════════════════════════════════════════

    private final Map<BlockPos, TargetType>  targets               = new ConcurrentHashMap<>();
    private final Set<ChunkPos>              scannedChunks         = new HashSet<>();
    private final Set<BlockPos>              checkedContainers     = new HashSet<>();
    private final List<EndermiteEntity>      endermiteTargets      = new ArrayList<>();
    private final List<ExperienceOrbEntity>  xpOrbTargets          = new ArrayList<>();
    private final List<MobEntity>            spawnerMobTargets     = new ArrayList<>();
    private final Set<Integer>               notifiedEndermites    = new HashSet<>();
    private final Set<Integer>               notifiedSpawnerMobs   = new HashSet<>();
    private final Set<Integer>               spawnerMobGlowingIds  = new HashSet<>();
    private final Set<Integer>               checkedEntityIds      = new HashSet<>();
    private final Set<Integer>               notifiedAnomalousMinecarts = new HashSet<>();
    private final Set<BlockPos>              spawnerTorches        = new HashSet<>();
    private final Set<BlockPos>              activeSpawners        = new HashSet<>();
    private final Map<BlockPos, Boolean> recognizedRooms = new HashMap<>();
    private final Map<BlockPos, List<MobEntity>> nearbyMobs = new HashMap<>();
    private final LinkedHashMap<BlockPos, Block> localEdits = new LinkedHashMap<>();
    private Object spawnerWorld;
    private int spawnerRefresh;
    private final Set<BlockPos> torchSources = new HashSet<>();
    private int                              spawnerActionBarCooldown = 0;

    // Breaking
    private boolean  isBreaking        = false;
    private boolean  isBreakingEntity  = false;
    private boolean  isBreakingChest   = false;
    private BlockPos blockToBreak      = null;
    private Entity   entityToBreak     = null;
    private int      breakDelayTimer   = 0;
    private int      previousSlot      = -1;
    private int      brokenChestsCount = 0;
    private int      lootFoundCount    = 0;

    // Auto-open
    private boolean  wasAutoOpened                  = false;
    private boolean  hasPlayedSoundForCurrentScreen = false;
    private BlockPos lastOpenedContainer            = null;
    private Entity   lastOpenedEntity               = null;
    private int      interactTimeoutTimer           = 0;

    // Silent open
    private boolean silentOpenPending        = false;
    private boolean silentFoundWhitelisted   = false;
    private boolean pendingBreakCheck        = false;
    private int     silentSlotReadRetryTimer = 0;

    // Dimension tracking
    private String lastDimension          = "";
    private int    dimensionChangeCooldown = 0;

    // ═══════════════════════════════════════════════════════════════════════════
    // Setting Groups (Consolidated)
    // ═══════════════════════════════════════════════════════════════════════════

    private final SettingGroup sgGeneral    = settings.getDefaultGroup();
    private final SettingGroup sgBlocks     = settings.createGroup("Targets - Blocks");
    private final SettingGroup sgAnomalies  = settings.createGroup("Targets - Anomalies");
    private final SettingGroup sgEntities   = settings.createGroup("Targets - Entities");
    private final SettingGroup sgAutomation = settings.createGroup("Automation");
    private final SettingGroup sgSafety     = settings.createGroup("Safety");
    private final SettingGroup sgBeam       = settings.createGroup("Beams");
    private final DungeonActivityTracker<ChunkPos> activity = new DungeonActivityTracker<>(settings.createGroup("Activity Detection"), this::showNearbyTorches, this::resetLootTargets);

    // ═══════════════════════════════════════════════════════════════════════════
    // Settings — General
    // ═══════════════════════════════════════════════════════════════════════════

    private final Setting<Integer> range = sgGeneral.add(new IntSetting.Builder()
        .name("range")
        .description("Detection range in chunks (1 chunk = 16 blocks). High values impact performance.")
        .defaultValue(16).min(1).max(128).sliderMin(1).sliderMax(64)
        .build()
    );

    private final Setting<Integer> dungeonYLevel = sgGeneral.add(new IntSetting.Builder()
        .name("dungeon-y-level")
        .description("Maximum Y level to scan. Anything above this is ignored.")
        .defaultValue(100).min(-64).max(320).sliderMin(-64).sliderMax(320)
        .onChanged(v -> {
            scannedChunks.clear();
            if (activity.enabled()) resetLootTargets();
            activity.clear();
            final int maxY = v; 
            targets.entrySet().removeIf(entry -> {
                TargetType type = entry.getValue();
                if (type == TargetType.CHEST_MINECART || type == TargetType.MISROTATED_CHEST_MINECART || type == TargetType.DISPLACED_CHEST_MINECART) return false;
                return entry.getKey().getY() > maxY;
            });
        })
        .build()
    );

    private final Setting<RenderMode> renderMode = sgGeneral.add(new EnumSetting.Builder<RenderMode>()
        .name("render-mode")
        .description("GLOW = layered bloom boxes. SPECTRAL = outline shader for entities, subtle fill for blocks. PULSE = fading in/out highlight.")
        .defaultValue(RenderMode.GLOW)
        .onChanged(v -> rebuildSpectralRegistry())
        .build()
    );

    private final Setting<Integer> glowLayers = sgGeneral.add(new IntSetting.Builder()
        .name("glow-layers").description("Number of bloom layers rendered around each target.")
        .defaultValue(4).min(1).sliderMax(8)
        .visible(() -> renderMode.get() == RenderMode.GLOW || renderMode.get() == RenderMode.PULSE)
        .build()
    );

    private final Setting<Double> glowSpread = sgGeneral.add(new DoubleSetting.Builder()
        .name("glow-spread").description("How far each bloom layer expands outward (in blocks).")
        .defaultValue(0.04).min(0.01).sliderMax(0.15)
        .visible(() -> renderMode.get() == RenderMode.GLOW || renderMode.get() == RenderMode.PULSE)
        .build()
    );

    private final Setting<Integer> glowBaseAlpha = sgGeneral.add(new IntSetting.Builder()
        .name("glow-base-alpha").description("Alpha of the innermost glow layer (0-255).")
        .defaultValue(60).min(10).sliderMax(150)
        .visible(() -> renderMode.get() == RenderMode.GLOW)
        .build()
    );

    private final Setting<Integer> spectralBlockFillAlpha = sgGeneral.add(new IntSetting.Builder()
        .name("spectral-block-fill-alpha")
        .description("Fill alpha for block targets in SPECTRAL mode (0 = invisible, 30 = subtle).")
        .defaultValue(30).min(0).max(120).sliderMax(80)
        .visible(() -> renderMode.get() == RenderMode.SPECTRAL)
        .build()
    );

    private final Setting<Double> pulseSpeed = sgGeneral.add(new DoubleSetting.Builder()
        .name("pulse-speed")
        .description("Pulse cycle speed. 1.0 = one full fade in/out per second.")
        .defaultValue(1.0).min(0.1).max(5.0).sliderMax(3.0)
        .visible(() -> renderMode.get() == RenderMode.PULSE).build()
    );

    private final Setting<Integer> pulseMinAlpha = sgGeneral.add(new IntSetting.Builder()
        .name("pulse-min-alpha")
        .description("Lowest alpha reached during the pulse (0 = invisible).")
        .defaultValue(15).min(0).max(255).sliderMax(100)
        .visible(() -> renderMode.get() == RenderMode.PULSE).build()
    );

    private final Setting<Integer> pulseMaxAlpha = sgGeneral.add(new IntSetting.Builder()
        .name("pulse-max-alpha")
        .description("Peak alpha reached during the pulse.")
        .defaultValue(220).min(15).max(255).sliderMax(255)
        .visible(() -> renderMode.get() == RenderMode.PULSE).build()
    );

    // ═══════════════════════════════════════════════════════════════════════════
    // Settings — Beams
    // ═══════════════════════════════════════════════════════════════════════════

    private final Setting<BeamStyle> beamStyle = sgBeam.add(new EnumSetting.Builder<BeamStyle>()
        .name("beam-style")
        .description("BOX = simple axis-aligned box beam. GUARDIAN = spinning guardian-style beam.")
        .defaultValue(BeamStyle.GUARDIAN)
        .build()
    );

    private final Setting<Integer> beamWidth = sgBeam.add(new IntSetting.Builder()
        .name("beam-width").description("Box beam width (in hundredths of a block).")
        .defaultValue(15).min(5).max(50).sliderMin(5).sliderMax(50)
        .visible(() -> beamStyle.get() == BeamStyle.BOX)
        .build()
    );

    private final Setting<Boolean> mergeBeams = sgBeam.add(new BoolSetting.Builder()
        .name("merge-beams").description("Merge beams for nearby targets to reduce clutter.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Double> mergeDistance = sgBeam.add(new DoubleSetting.Builder()
        .name("merge-distance").description("Distance within which beams are merged.")
        .defaultValue(2.0).min(0).sliderMax(10).visible(mergeBeams::get)
        .build()
    );

    private final Setting<Double> guardianBeamRadius = sgBeam.add(new DoubleSetting.Builder()
        .name("guardian-radius")
        .description("Radius of the guardian beam strands from centre (blocks).")
        .defaultValue(0.08).min(0.01).max(0.6).sliderMax(0.3)
        .visible(() -> beamStyle.get() == BeamStyle.GUARDIAN)
        .build()
    );

    private final Setting<Integer> guardianStrands = sgBeam.add(new IntSetting.Builder()
        .name("guardian-strands")
        .description("Number of spinning flat quads that make up the beam (2-8).")
        .defaultValue(4).min(2).max(8).sliderMax(8)
        .visible(() -> beamStyle.get() == BeamStyle.GUARDIAN)
        .build()
    );

    private final Setting<Double> guardianSpinSpeed = sgBeam.add(new DoubleSetting.Builder()
        .name("guardian-spin-speed")
        .description("How fast the beam rotates. 1.0 = one full revolution every ~6 seconds.")
        .defaultValue(1.0).min(0.1).max(5.0).sliderMax(3.0)
        .visible(() -> beamStyle.get() == BeamStyle.GUARDIAN)
        .build()
    );

    private final Setting<Integer> guardianCoreAlpha = sgBeam.add(new IntSetting.Builder()
        .name("guardian-core-alpha")
        .description("Alpha of the solid centre core of the guardian beam (0 = no core).")
        .defaultValue(90).min(0).max(255).sliderMax(200)
        .visible(() -> beamStyle.get() == BeamStyle.GUARDIAN)
        .build()
    );

    private final Setting<Integer> guardianStrandAlpha = sgBeam.add(new IntSetting.Builder()
        .name("guardian-strand-alpha")
        .description("Alpha of the outer spinning strands.")
        .defaultValue(160).min(10).max(255).sliderMax(255)
        .visible(() -> beamStyle.get() == BeamStyle.GUARDIAN)
        .build()
    );

    private final Setting<Boolean> guardianGlow = sgBeam.add(new BoolSetting.Builder()
        .name("guardian-glow")
        .description("Add a soft bloom halo around the guardian beam.")
        .defaultValue(true)
        .visible(() -> beamStyle.get() == BeamStyle.GUARDIAN)
        .build()
    );

    private final Setting<Double> guardianGlowRadius = sgBeam.add(new DoubleSetting.Builder()
        .name("guardian-glow-radius")
        .description("Radius of the bloom halo around the guardian beam.")
        .defaultValue(0.18).min(0.02).max(1.0).sliderMax(0.5)
        .visible(() -> beamStyle.get() == BeamStyle.GUARDIAN && guardianGlow.get())
        .build()
    );

    private final Setting<ChestBeamMode> chestBeamMode = sgBeam.add(new EnumSetting.Builder<ChestBeamMode>()
        .name("chest-beam-mode")
        .description("Connecting beams from chests to the sky. NONE = disabled. NEAREST = beam on closest chest only. ALL = beams on every chest in range.")
        .defaultValue(ChestBeamMode.NONE)
        .visible(() -> this.trackChests.get() && !activity.beams())
        .build()
    );

    private final Setting<Integer> chestBeamMinY = sgBeam.add(new IntSetting.Builder()
        .name("chest-beam-y-level")
        .description("Only renders beams on chests at or above this Y level.")
        .defaultValue(-64).min(-64).max(320).sliderMin(-64).sliderMax(320)
        .visible(this::showChestBeamSettings)
        .build()
    );

    private final Setting<SettingColor> chestBeamColor = sgBeam.add(new ColorSetting.Builder()
        .name("chest-beam-color")
        .description("Color of the beams drawn on chests.")
        .defaultValue(new SettingColor(255, 215, 0, 180))
        .visible(this::showChestBeamSettings)
        .build()
    );

    private boolean showChestBeamSettings() {
        return trackChests.get() && !activity.beams() && chestBeamMode.get() != ChestBeamMode.NONE;
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Settings — Targets - Blocks
    // ═══════════════════════════════════════════════════════════════════════════

    private final Setting<Boolean> trackSpawners = sgBlocks.add(new BoolSetting.Builder()
        .name("track-spawners").description("Highlight monster spawners.").defaultValue(true)
        .build()
    );

    private final Setting<SettingColor> spawnerColor = sgBlocks.add(new ColorSetting.Builder()
        .name("spawner-color").description("Monster spawner highlight color.")
        .defaultValue(new SettingColor(255, 0, 0, 255))
        .visible(trackSpawners::get).build()
    );

    private final Setting<Boolean> highlightSpawnerTorches = sgBlocks.add(new BoolSetting.Builder()
        .name("highlight-spawner-torches").description("Highlight nearby torches. Only torches touching the spawner count as activity.")
        .defaultValue(true).visible(trackSpawners::get)
        .build()
    );

    private boolean showNearbyTorches() {
        return trackSpawners.get() && highlightSpawnerTorches.get();
    }

    private final Setting<Boolean> trackChests = sgBlocks.add(new BoolSetting.Builder()
        .name("track-chests").description("Highlight chests and allow chest automation. Activity scoring and activity beams remain independent.")
        .defaultValue(true)
        .onChanged(v -> { if (!activity.enabled()) resetLootTargets(); })
        .build()
    );

    private final Setting<SettingColor> chestColor = sgBlocks.add(new ColorSetting.Builder()
        .name("chest-color").description("Chest highlight color.")
        .defaultValue(new SettingColor(255, 215, 0, 255))
        .visible(trackChests::get).build()
    );

    private final Setting<Boolean> scanCustomBlocks = sgBlocks.add(new BoolSetting.Builder()
        .name("scan-blocks")
        .description("Highlight selected blocks in the surrounding area.")
        .defaultValue(true)
        .onChanged(v -> { targets.entrySet().removeIf(e -> e.getValue() == TargetType.CUSTOM_BLOCK); scannedChunks.clear(); })
        .build()
    );

    private final Setting<List<Block>> filterBlocks = sgBlocks.add(new BlockListSetting.Builder()
        .name("blocks").description("Blocks to search for and highlight in the world.")
        .defaultValue(List.of(Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.COBBLED_DEEPSLATE, Blocks.NETHERRACK))
        .onChanged(v -> { targets.entrySet().removeIf(e -> e.getValue() == TargetType.CUSTOM_BLOCK); scannedChunks.clear(); })
        .visible(scanCustomBlocks::get).build()
    );

    private final Setting<SettingColor> customBlockColor = sgBlocks.add(new ColorSetting.Builder()
        .name("block-color").description("Highlight color for the selected blocks.")
        .defaultValue(new SettingColor(128, 200, 128, 255))
        .visible(scanCustomBlocks::get).build()
    );

    private final Setting<Keybind> toggleBlocksKey = sgBlocks.add(new KeybindSetting.Builder()
        .name("toggle-key").description("Key to toggle custom block scanning on/off.")
        .defaultValue(Keybind.none())
        .action(() -> {
            if (mc.currentScreen != null) return;
            boolean newValue = !scanCustomBlocks.get();
            scanCustomBlocks.set(newValue);
            if (mc.player != null) info("Custom Blocks Highlight toggled %s.", newValue ? "§aON" : "§cOFF");
        })
        .build()
    );

    // ═══════════════════════════════════════════════════════════════════════════
    // Settings — Targets - Anomalies
    // ═══════════════════════════════════════════════════════════════════════════

    private final Setting<Boolean> trackMisrotatedDeepslate = sgAnomalies.add(new BoolSetting.Builder()
        .name("misrotated-deepslate")
        .description("Highlights Deepslate blocks facing the wrong direction (axis ≠ Y).")
        .defaultValue(false)
        .onChanged(v -> { targets.entrySet().removeIf(e -> e.getValue() == TargetType.MISROTATED_DEEPSLATE); scannedChunks.clear(); })
        .build()
    );

    private final Setting<SettingColor> misrotatedDeepslateColor = sgAnomalies.add(new ColorSetting.Builder()
        .name("misrotated-deepslate-color").description("Highlight color for misrotated Deepslate blocks.")
        .defaultValue(new SettingColor(0, 180, 255, 255))
        .visible(trackMisrotatedDeepslate::get).build()
    );

    private final Setting<Boolean> trackLowYStoneDirt = sgAnomalies.add(new BoolSetting.Builder()
        .name("low-y-stone-dirt")
        .description("Highlights Stone and Dirt below a specified Y level.")
        .defaultValue(false)
        .onChanged(v -> { targets.entrySet().removeIf(e -> e.getValue() == TargetType.LOW_Y_STONE_DIRT); scannedChunks.clear(); })
        .build()
    );

    private final Setting<Integer> lowYLevel = sgAnomalies.add(new IntSetting.Builder()
        .name("low-y-level")
        .description("The Y level below which Stone and Dirt will be highlighted.")
        .defaultValue(-5).min(-64).max(320)
        .visible(trackLowYStoneDirt::get)
        .onChanged(v -> { targets.entrySet().removeIf(e -> e.getValue() == TargetType.LOW_Y_STONE_DIRT); scannedChunks.clear(); })
        .build()
    );

    private final Setting<SettingColor> lowYStoneDirtColor = sgAnomalies.add(new ColorSetting.Builder()
        .name("low-y-color")
        .description("Highlight color for Stone and Dirt below the Y level.")
        .defaultValue(new SettingColor(128, 128, 128, 255))
        .visible(trackLowYStoneDirt::get).build()
    );

    // ═══════════════════════════════════════════════════════════════════════════
    // Settings — Targets - Entities
    // ═══════════════════════════════════════════════════════════════════════════

    private final Setting<Boolean> trackChestMinecarts = sgEntities.add(new BoolSetting.Builder()
        .name("track-chest-minecarts").description("Highlight chest minecarts.").defaultValue(true)
        .build()
    );

    private final Setting<SettingColor> chestMinecartColor = sgEntities.add(new ColorSetting.Builder()
        .name("chest-minecart-color").description("Chest minecart highlight color.")
        .defaultValue(new SettingColor(255, 180, 0, 255))
        .visible(trackChestMinecarts::get).build()
    );

    private final Setting<Boolean> trackAnomalousMinecarts = sgEntities.add(new BoolSetting.Builder()
        .name("minecart-anomalies")
        .description("Highlights chest minecarts that are physically displaced or facing wrong angles.")
        .defaultValue(true).visible(trackChestMinecarts::get)
        .build()
    );

    private final Setting<SettingColor> misrotatedMinecartColor = sgEntities.add(new ColorSetting.Builder()
        .name("misrotated-minecart-color").description("Color for misrotated chest minecarts.")
        .defaultValue(new SettingColor(180, 0, 255, 255)) // Purple
        .visible(() -> trackChestMinecarts.get() && trackAnomalousMinecarts.get()).build()
    );

    private final Setting<SettingColor> displacedMinecartColor = sgEntities.add(new ColorSetting.Builder()
        .name("displaced-minecart-color").description("Color for physically displaced chest minecarts.")
        .defaultValue(new SettingColor(0, 255, 255, 255)) // Cyan
        .visible(() -> trackChestMinecarts.get() && trackAnomalousMinecarts.get()).build()
    );

    private final Setting<Boolean> trackEndermites = sgEntities.add(new BoolSetting.Builder()
        .name("track-endermites").description("Highlights Endermites in the Overworld.").defaultValue(false)
        .build()
    );

    private final Setting<SettingColor> endermiteColor = sgEntities.add(new ColorSetting.Builder()
        .name("endermite-color").description("The highlight color for Endermites.")
        .defaultValue(new SettingColor(138, 43, 226, 255))
        .visible(trackEndermites::get).build()
    );

    private final Setting<Boolean> trackXpOrbs = sgEntities.add(new BoolSetting.Builder()
        .name("track-xp-orbs")
        .description("Highlights Experience Orbs in the world.")
        .defaultValue(true)
        .build()
    );

    private final Setting<SettingColor> xpOrbColor = sgEntities.add(new ColorSetting.Builder()
        .name("xp-orb-color")
        .description("The highlight color for Experience Orbs.")
        .defaultValue(new SettingColor(255, 255, 0, 255))
        .visible(trackXpOrbs::get).build()
    );

    private final Setting<Boolean> trackSpawnerMobs = sgEntities.add(new BoolSetting.Builder()
        .name("track-spawner-mobs")
        .description("Highlight mobs and alert on active spawners. Activity Detection requires a qualifying loot room.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Double> spawnerChestRadius = sgEntities.add(new DoubleSetting.Builder()
        .name("spawner-chest-radius")
        .description("Fallback radius for a tracked chest when the dungeon structure is not recognised.")
        .defaultValue(6.0).min(1.0).sliderMax(15.0)
        .visible(() -> trackSpawnerMobs.get() && trackChests.get() && !activity.enabled())
        .build()
    );

    private final Setting<SettingColor> spawnerMobColor = sgEntities.add(new ColorSetting.Builder()
        .name("spawner-mob-color")
        .description("The highlight color for mobs near a spawner.")
        .defaultValue(new SettingColor(255, 100, 0, 255))
        .visible(trackSpawnerMobs::get).build()
    );

    private final Setting<SettingColor> activeSpawnerColor = sgEntities.add(new ColorSetting.Builder()
        .name("active-spawner-color")
        .description("Shared colour for active spawner highlights and beams.")
        .defaultValue(new SettingColor(255, 50, 50, 255)) // Bright Red
        .visible(() -> trackSpawnerMobs.get() && (trackSpawners.get() || (!activity.beams() && this.spawnerBeams.get())))
        .build());

    private final Setting<Boolean> spawnerBeams = sgEntities.add(new BoolSetting.Builder()
        .name("spawner-beams").description("Show active spawner beams when Activity Beams are off.")
        .defaultValue(true).visible(() -> trackSpawnerMobs.get() && !activity.beams()).build());

    private final Setting<Double> spawnerAlertVolume = sgEntities.add(new DoubleSetting.Builder()
        .name("alert-volume")
        .description("Volume of the spawner activation alert sound.")
        .defaultValue(1.0).min(0).sliderMax(1.0)
        .visible(trackSpawnerMobs::get)
        .build());

    // ═══════════════════════════════════════════════════════════════════════════
    // Settings — Automation
    // ═══════════════════════════════════════════════════════════════════════════

    private final Setting<Boolean> autoOpen = sgAutomation.add(new BoolSetting.Builder()
        .name("auto-open")
        .description("Automatically opens and checks nearby containers.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> silentMode = sgAutomation.add(new BoolSetting.Builder()
        .name("silent-mode")
        .description("Open containers invisibly and switch tools silently.")
        .defaultValue(true).visible(autoOpen::get)
        .build()
    );

    private final Setting<Boolean> autoBreak = sgAutomation.add(new BoolSetting.Builder()
        .name("auto-break")
        .description("Automatically break empty containers after opening them.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Integer> breakDelay = sgAutomation.add(new IntSetting.Builder()
        .name("break-delay").description("Ticks to wait before breaking an empty container.")
        .defaultValue(5).min(0).max(40).sliderMin(0).sliderMax(20)
        .visible(autoBreak::get)
        .build()
    );

    private final Setting<List<Item>> whitelistedItems = sgAutomation.add(new ItemListSetting.Builder()
        .name("whitelisted-items")
        .description("Items to look for — if found the container is left open and a sound plays.")
        .defaultValue(List.of(
            Items.ENCHANTED_GOLDEN_APPLE,
            Items.ENDER_CHEST,
            Items.SHULKER_BOX,
            Items.WHITE_SHULKER_BOX,      Items.ORANGE_SHULKER_BOX,
            Items.MAGENTA_SHULKER_BOX,    Items.LIGHT_BLUE_SHULKER_BOX,
            Items.YELLOW_SHULKER_BOX,     Items.LIME_SHULKER_BOX,
            Items.PINK_SHULKER_BOX,       Items.GRAY_SHULKER_BOX,
            Items.LIGHT_GRAY_SHULKER_BOX, Items.CYAN_SHULKER_BOX,
            Items.PURPLE_SHULKER_BOX,     Items.BLUE_SHULKER_BOX,
            Items.BROWN_SHULKER_BOX,      Items.GREEN_SHULKER_BOX,
            Items.RED_SHULKER_BOX,        Items.BLACK_SHULKER_BOX
        ))
        .visible(autoOpen::get)
        .build()
    );

    private final Setting<Boolean> autoBreakSpawners = sgAutomation.add(new BoolSetting.Builder()
        .name("auto-break-spawners").description("Automatically break spawners in range.").defaultValue(false)
        .build()
    );

    private final Setting<Integer> spawnerBreakRange = sgAutomation.add(new IntSetting.Builder()
        .name("spawner-break-range").description("Range in blocks to break spawners.")
        .defaultValue(5).min(1).max(10).sliderRange(1, 10)
        .visible(autoBreakSpawners::get).build()
    );

    private final Setting<Integer> spawnerBreakDelay = sgAutomation.add(new IntSetting.Builder()
        .name("spawner-break-delay").description("Ticks to wait before breaking a spawner.")
        .defaultValue(5).min(0).max(20)
        .visible(autoBreakSpawners::get).build()
    );

    private final Setting<Boolean> prioritizeSpawners = sgAutomation.add(new BoolSetting.Builder()
        .name("prioritize-spawners")
        .description("Break spawners before opening chests when both auto-break and auto-open are active.")
        .defaultValue(true).visible(() -> autoOpen.get() && autoBreakSpawners.get() && !activity.enabled())
        .build()
    );

    // ═══════════════════════════════════════════════════════════════════════════
    // Settings — Safety
    // ═══════════════════════════════════════════════════════════════════════════

    private final Setting<Boolean> autoDisableOnLowHealth = sgSafety.add(new BoolSetting.Builder()
        .name("auto-disable-on-low-health")
        .description("Automatically disables the module if health is critically low with a totem equipped.")
        .defaultValue(true).build()
    );

    private final Setting<Integer> lowHealthThreshold = sgSafety.add(new IntSetting.Builder()
        .name("low-health-threshold").description("Health level (in hearts) to trigger auto-disable.")
        .defaultValue(3).min(1).max(10).sliderRange(1, 5)
        .visible(autoDisableOnLowHealth::get).build()
    );

    // ═══════════════════════════════════════════════════════════════════════════
    // Multi-Version Registry Helpers (1.21.4 - 1.21.11)
    // ═══════════════════════════════════════════════════════════════════════════
    private static Item optItem(String path) {
        net.minecraft.util.Identifier id = net.minecraft.util.Identifier.ofVanilla(path);
        return net.minecraft.registry.Registries.ITEM.containsId(id) ? net.minecraft.registry.Registries.ITEM.get(id) : null;
    }

    private static Block optBlock(String path) {
        net.minecraft.util.Identifier id = net.minecraft.util.Identifier.ofVanilla(path);
        return net.minecraft.registry.Registries.BLOCK.containsId(id) ? net.minecraft.registry.Registries.BLOCK.get(id) : null;
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Constructor
    // ═══════════════════════════════════════════════════════════════════════════

    public DungeonAssistant() {
        super(Tim.CATEGORY, "dungeon-assistant",
            "Highlights dungeon elements: spawners, chests, and dungeon blocks.");
    }

    @Override
    public Module fromTag(NbtCompound tag) {
        super.fromTag(tag);
        if (tag.get("settings") instanceof NbtCompound settings && settings.get("groups") instanceof NbtList groups) {
            for (var item : groups) {
                if (!(item instanceof NbtCompound group) || !(group.get("settings") instanceof NbtList entries)) continue;
                for (var entry : entries) {
                    if (!(entry instanceof NbtCompound old)) continue;
                    var key = old.get("name");
                    if (NbtString.of("minimum-activity-score").equals(key) && old.get("value") instanceof NbtInt score
                        && score.intValue() > DungeonActivity.MAX_SCORE) activity.useMaximumScore();
                    if (NbtString.of("spawner-beam-mode").equals(key) && NbtString.of("NONE").equals(old.get("value")))
                        spawnerBeams.set(false);
                    if (NbtString.of("spawner-beam-color").equals(key) && !activeSpawnerColor.wasChanged())
                        activeSpawnerColor.fromTag(old);
                    if (NbtString.of("spawner-torch-color").equals(key) && !activity.torchColorSetting().wasChanged())
                        activity.torchColorSetting().fromTag(old);
                    if (NbtString.of("torched-spawner-beam-color").equals(key) && !activity.torchColorSetting().wasChanged())
                        activity.torchColorSetting().fromTag(old);
                    if (NbtString.of("detect-torched-spawner").equals(key) && !activity.roomLightSetting().wasChanged())
                        activity.roomLightSetting().fromTag(old);
                }
            }
        }
        return this;
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Lifecycle
    // ═══════════════════════════════════════════════════════════════════════════

    @Override
    public void onActivate() {
        resetSpawnerCache(mc.world);
        activity.clear();
        targets.clear();
        scannedChunks.clear();
        checkedContainers.clear();
        endermiteTargets.clear();
        xpOrbTargets.clear();
        spawnerMobTargets.clear();
        notifiedEndermites.clear();
        notifiedSpawnerMobs.clear();
        spawnerMobGlowingIds.clear();
        checkedEntityIds.clear();
        notifiedAnomalousMinecarts.clear();
        activeSpawners.clear();
        spawnerActionBarCooldown = 0;
        brokenChestsCount = 0;
        lootFoundCount    = 0;
        isBreakingChest = false;
        hasPlayedSoundForCurrentScreen = false;
        GlowingRegistry.clear(DungeonAssistant.class);

        if (mc.player != null && mc.world != null) {
            info("§6Dungeon Assistant activated");
            if (mc.world.getRegistryKey() != null) {
                lastDimension = mc.world.getRegistryKey().getValue().toString();
            }
        }
        
        rebuildSpectralRegistry();
    }

    @Override
    public void onDeactivate() {
        activity.clear();
        if (isBreaking && mc.interactionManager != null) {
            mc.interactionManager.cancelBlockBreaking();
        }
        resetSpawnerCache(null);
        restoreSlot();
        GlowingRegistry.clear(DungeonAssistant.class);

        targets.clear();
        scannedChunks.clear();
        checkedContainers.clear();
        endermiteTargets.clear();
        xpOrbTargets.clear();
        spawnerMobTargets.clear();
        notifiedEndermites.clear();
        notifiedSpawnerMobs.clear();
        spawnerMobGlowingIds.clear();
        checkedEntityIds.clear();
        notifiedAnomalousMinecarts.clear();
        activeSpawners.clear();
        spawnerActionBarCooldown = 0;

    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Event Handlers
    // ═══════════════════════════════════════════════════════════════════════════

    @EventHandler
    private void onOpenScreen(OpenScreenEvent event) {
        if (mc.player == null || mc.world == null) return;

        if (wasAutoOpened) {
            interactTimeoutTimer = 0;
            if (autoOpen.get() && silentMode.get()
                    && event.screen instanceof HandledScreen<?>
                    && !(event.screen instanceof InventoryScreen)) {
                silentOpenPending = true;
                silentSlotReadRetryTimer = 0;
            }
            return;
        }

        HitResult hit = mc.crosshairTarget;
        if (hit != null) {
            if (hit.getType() == HitResult.Type.BLOCK) {
                lastOpenedContainer = ((BlockHitResult) hit).getBlockPos();
                lastOpenedEntity = null;
            } else if (hit.getType() == HitResult.Type.ENTITY) {
                EntityHitResult entityHit = (EntityHitResult) hit;
                if (entityHit.getEntity() instanceof ChestMinecartEntity) {
                    lastOpenedEntity    = entityHit.getEntity();
                    lastOpenedContainer = null;
                }
            }
        }
    }

    private void resetSpawnerCache(Object world) {
        if (activity.enabled()) resetLootTargets();
        resetSoftState();
        isBreaking = isBreakingChest = isBreakingEntity = false;
        blockToBreak = null;
        entityToBreak = null;
        breakDelayTimer = 0;
        checkedContainers.clear();
        torchSources.clear();
        spawnerWorld = world;
        nearbyMobs.clear();
        localEdits.clear();
        recognizedRooms.clear();
        spawnerTorches.clear();
        spawnerRefresh = 0;
    }

    private void recordEdit(BlockPos pos, Block block) {
        if (mc.world == null || mc.world != spawnerWorld || !"minecraft:overworld".equals(lastDimension)) return;
        localEdits.putLast(pos.toImmutable(), block);
        if (localEdits.size() > 8192) localEdits.pollFirstEntry();
    }

    @EventHandler
    private void onBreakBlock(BreakBlockEvent event) {
        if (!event.isCancelled()) recordEdit(event.blockPos, Blocks.AIR);
    }

    @EventHandler
    private void onPlaceBlock(PlaceBlockEvent event) {
        if (!event.isCancelled()) recordEdit(event.blockPos, event.block);
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (spawnerWorld != mc.world) resetSpawnerCache(mc.world);
        if (mc.player == null || mc.world == null) {
            activity.clear();
            return;
        }
        if (performSafetyChecks()) return;
        if (activity.enabled()) updateScanningLogic();
        updateBreakingLogic();
        updateContainerLogic();
        if (!activity.enabled()) updateScanningLogic();
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (mc.player == null || mc.world == null) return;

        boolean isSpectral = renderMode.get() == RenderMode.SPECTRAL;
        boolean isPulse    = renderMode.get() == RenderMode.PULSE;
        Set<BlockPos> toRemove = new HashSet<>();
        List<BeamData> beamsToRender = new ArrayList<>();

        for (Map.Entry<BlockPos, TargetType> entry : targets.entrySet()) {
            BlockPos   pos  = entry.getKey();
            TargetType type = entry.getValue();

            Box renderBox;
            SettingColor color;
            java.util.UUID minecartId = null;

            if (type == TargetType.CHEST_MINECART || type == TargetType.MISROTATED_CHEST_MINECART || type == TargetType.DISPLACED_CHEST_MINECART) {
                Box queryBox = new Box(pos).expand(0.5);
                List<ChestMinecartEntity> minecarts = mc.world.getEntitiesByClass(
                    ChestMinecartEntity.class, queryBox, entity -> true);
                if (minecarts.isEmpty()) { toRemove.add(pos); continue; }

                ChestMinecartEntity cart = minecarts.get(0);
                minecartId = cart.getUuid();
                renderBox = getMinecartChestBox(cart);
                color = getColor(type);

                if (type == TargetType.MISROTATED_CHEST_MINECART || type == TargetType.DISPLACED_CHEST_MINECART) {
                    SettingColor beamColor = color;
                    StorageHighlights.INSTANCE.beamEntity(minecartId, renderBox, StorageHighlights.SPECIAL, "DungeonAssistant",
                        box -> beamsToRender.add(new BeamData(box, beamColor)));
                }

            } else {
                if (!mc.world.getChunkManager().isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) continue;
                if (mc.world.getBlockState(pos).isAir()) { toRemove.add(pos); continue; }

                Block currentBlock = mc.world.getBlockState(pos).getBlock();
                if (type == TargetType.SPAWNER || type == TargetType.CHEST || type == TargetType.MISROTATED_DEEPSLATE || type == TargetType.LOW_Y_STONE_DIRT) {
                    if (!validateBlockType(currentBlock, type)) { toRemove.add(pos); continue; }
                }

                renderBox = createPaddedBox(pos);
                color = getColor(type);

                if (type == TargetType.SPAWNER && trackSpawners.get() && activeSpawners.contains(pos)) {
                    color = activeSpawnerColor.get();
                }
            }

            if (color == null) continue;

            SettingColor targetColor = color;
            boolean spectralCart = isSpectral && minecartId != null;
            java.util.function.Consumer<Box> draw = box -> {
                if (spectralCart) {
                    event.renderer.box(box, withAlpha(targetColor, 0), withAlpha(targetColor, 200), ShapeMode.Sides, 0);
                } else {
                    renderBlockHighlight(event, box, targetColor, 255);
                }
            };
            if (type == TargetType.CHEST) StorageHighlights.INSTANCE.highlight(pos, renderBox, StorageHighlights.GENERAL, "DungeonAssistant", draw);
            else if (minecartId != null) StorageHighlights.INSTANCE.highlightEntity(minecartId, renderBox,
                type == TargetType.CHEST_MINECART ? StorageHighlights.GENERAL : StorageHighlights.SPECIAL, "DungeonAssistant", draw);
            else draw.accept(renderBox);
        }

        for (BlockPos pos : toRemove) {
            targets.remove(pos);
        }

        if (!spawnerTorches.isEmpty() && showNearbyTorches()) {
            SettingColor torchColor = activity.color(DungeonActivity.Kind.ROOM_LIGHT);
            for (BlockPos pos : spawnerTorches) {
                if (!mc.world.getChunkManager().isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) continue;
                renderBlockHighlight(event, createPaddedBox(pos), torchColor, 255);
            }
        }

        if (trackEndermites.get() && !endermiteTargets.isEmpty()) {
            SettingColor color = endermiteColor.get();
            for (EndermiteEntity endermite : endermiteTargets) {
                if (!endermite.isAlive()) continue;

                Box entityBox = endermite.getBoundingBox();
                beamsToRender.add(new BeamData(entityBox, color));

                if (isSpectral) {
                    event.renderer.box(entityBox, withAlpha(color, 0), withAlpha(color, 200), ShapeMode.Lines, 0);
                } else if (isPulse) {
                    renderPulseBox(event, entityBox, color);
                } else {
                    renderGlowLayers(event, entityBox, color);
                    event.renderer.box(entityBox, withAlpha(color, 0), color, ShapeMode.Lines, 0);
                }
            }
        }

        if (trackXpOrbs.get() && !xpOrbTargets.isEmpty()) {
            SettingColor color = xpOrbColor.get();
            for (ExperienceOrbEntity orb : xpOrbTargets) {
                if (!orb.isAlive()) continue;
                Box orbBox = orb.getBoundingBox();

                if (isSpectral) {
                    event.renderer.box(orbBox, withAlpha(color, 0), withAlpha(color, 200), ShapeMode.Lines, 0);
                } else if (isPulse) {
                    renderPulseBox(event, orbBox, color);
                } else {
                    renderGlowLayers(event, orbBox, color);
                    event.renderer.box(orbBox, withAlpha(color, 0), color, ShapeMode.Lines, 0);
                }
            }
        }

        if (trackSpawnerMobs.get() && !spawnerMobTargets.isEmpty()) {
            SettingColor color = spawnerMobColor.get();
            for (MobEntity mob : spawnerMobTargets) {
                if (!mob.isAlive()) continue;
                Box entityBox = mob.getBoundingBox();

                if (isSpectral) {
                    event.renderer.box(entityBox, withAlpha(color, 0), withAlpha(color, 200), ShapeMode.Lines, 0);
                } else if (isPulse) {
                    renderPulseBox(event, entityBox, color);
                } else {
                    renderGlowLayers(event, entityBox, color);
                    event.renderer.box(entityBox, withAlpha(color, 0), color, ShapeMode.Lines, 0);
                }
            }
        }

        // Chest Beams Collection
        if (showChestBeamSettings()) {
            double maxDistSq = Math.pow(range.get() * 16, 2);
            SettingColor beamColor = chestBeamColor.get();
            int minY = chestBeamMinY.get();

            List<BlockPos> chests = targets.entrySet().stream()
                .filter(e -> e.getValue() == TargetType.CHEST)
                .map(Map.Entry::getKey)
                .filter(pos -> inHorizontalRange(pos.getX(), pos.getZ(), maxDistSq))
                .filter(pos -> pos.getY() >= minY)
                .filter(pos -> mc.world.getChunkManager().isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4))
                .filter(pos -> !mc.world.getBlockState(pos).isAir())
                .sorted(Comparator.comparingDouble(pos -> pos.getSquaredDistance(com.example.addon.utils.MinecraftCompat.position(mc.player))))
                .toList();

            if (!chests.isEmpty()) {
                if (chestBeamMode.get() == ChestBeamMode.NEAREST) {
                    BlockPos pos = chests.get(0);
                    StorageHighlights.INSTANCE.beam(pos, createPaddedBox(pos), StorageHighlights.GENERAL, "DungeonAssistant",
                        box -> beamsToRender.add(new BeamData(box, beamColor)));
                } else { // ALL
                    for (BlockPos pos : chests) {
                        StorageHighlights.INSTANCE.beam(pos, createPaddedBox(pos), StorageHighlights.GENERAL, "DungeonAssistant",
                            box -> beamsToRender.add(new BeamData(box, beamColor)));
                    }
                }
            }
        }

        // Active Spawner Beams Collection
        if (!activity.beams() && trackSpawnerMobs.get() && spawnerBeams.get() && !activeSpawners.isEmpty()) {
            SettingColor activeBeamColor = activeSpawnerColor.get();
            double maxDistSq = Math.pow(range.get() * 16, 2);
            
            for (BlockPos pos : activeSpawners) {
                if (!mc.world.getChunkManager().isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) continue;
                if (!inHorizontalRange(pos.getX(), pos.getZ(), maxDistSq)) continue;
                if (mc.world.getBlockState(pos).isAir()) continue;
                
                beamsToRender.add(new BeamData(createPaddedBox(pos), activeBeamColor));
            }
        }

        renderActivity(event);
        StorageHighlights.INSTANCE.after(() -> renderBeams(event, beamsToRender));
    }

    public String activitySummary(boolean hideEmpty) { return activity.summary(mc.world, hideEmpty); }

    boolean highlightsDungeonRoutes() {
        return isActive() && activity.enabled() && activity.highlight()
            && mc.world != null && mc.world.getRegistryKey().equals(World.OVERWORLD);
    }

    private boolean inHorizontalRange(int x, int z, double rangeSq) {
        double dx = x + 0.5 - mc.player.getX(), dz = z + 0.5 - mc.player.getZ();
        return dx * dx + dz * dz <= rangeSq;
    }

    private Box evidenceBox(Span span) {
        return new Box(span.minX(), span.minY(), span.minZ(), span.maxX() + 1, span.maxY() + 1, span.maxZ() + 1);
    }

    private void renderEvidence(Render3DEvent event, DungeonActivity.Evidence clue, boolean qualified) {
        SettingColor color = activity.color(clue.kind());
        if (qualified && activity.evidenceBeams() && clue.shaft() != null) {
            Span shaft = clue.shaft();
            renderBeam(event, evidenceBox(shaft), color, shaft.maxY() + 1, mc.world.getBottomY() + mc.world.getHeight());
        }
        if (!activity.highlight()) return;
        var b = clue.point();
        if (clue.kind() == DungeonActivity.Kind.ROOM_LIGHT && showNearbyTorches()
            && spawnerTorches.contains(new BlockPos(b.x(), b.y(), b.z()))) return;
        int opacity = activity.evidenceOpacity();
        boolean path = activity.showPath() && !clue.path().isEmpty();
        if (path) {
            for (Span span : clue.path()) renderBlockHighlight(event, evidenceBox(span), color, opacity);
        }
        if (!path || activity.showEntrance()) {
            Box marker = createPaddedBox(new BlockPos(b.x(), b.y(), b.z()));
            renderBlockHighlight(event, path ? marker.expand(0.06) : marker, color, opacity);
        }
    }

    private void renderActivity(Render3DEvent event) {
        activity.renderSplitShafts(mc.world, event);
        for (var clue : activity.previews(mc.world)) renderEvidence(event, clue, false);
        for (Room room : activity.rooms(mc.world)) {
            int count = activity.segmented() ? room.evidence().size() : 1;
            for (var clue : room.routes()) renderEvidence(event, clue, true);
            for (var clue : room.evidence()) if (clue.path().isEmpty()) renderEvidence(event, clue, true);
            if (!activity.beams()) continue;
            for (var p : room.chests()) {
                BlockPos pos = new BlockPos(p.x(), p.y(), p.z());
                int height = mc.world.getBottomY() + mc.world.getHeight() - p.y();
                StorageHighlights.INSTANCE.beam(pos, createPaddedBox(pos), StorageHighlights.SPECIAL, "DungeonAssistant", box -> {
                    for (int i = 0; i < count; i++) {
                        SettingColor color = activity.color(room.evidence().get(i).kind());
                        renderBeam(event, box, color, p.y() + height * i / count, p.y() + height * (i + 1) / count);
                    }
                });
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Beam Dispatch & Rendering
    // ═══════════════════════════════════════════════════════════════════════════

    private void renderBeams(Render3DEvent event, List<BeamData> beams) {
        if (beams.isEmpty()) return;
        if (mergeBeams.get()) {
            List<BeamData> merged = new ArrayList<>();
            double distSq = Math.pow(mergeDistance.get(), 2);
            for (BeamData beam : beams) {
                boolean skip = false;
                double bx = (beam.box.minX + beam.box.maxX) / 2.0;
                double bz = (beam.box.minZ + beam.box.maxZ) / 2.0;
                for (BeamData m : merged) {
                    double mx = (m.box.minX + m.box.maxX) / 2.0;
                    double mz = (m.box.minZ + m.box.maxZ) / 2.0;
                    if (Math.pow(bx - mx, 2) + Math.pow(bz - mz, 2) <= distSq) { skip = true; break; }
                }
                if (!skip) merged.add(beam);
            }
            beams = merged;
        }
        int bottom = mc.world.getBottomY();
        for (BeamData beam : beams) renderBeam(event, beam.box, beam.color, bottom, bottom + mc.world.getHeight());
    }

    private void renderBeam(Render3DEvent event, Box box, SettingColor color, int bottom, int top) {
        if (beamStyle.get() == BeamStyle.GUARDIAN) renderGuardianBeam(event, box, color, bottom, top);
        else renderBoxBeam(event, box, color, bottom, top);
    }

    private void renderBoxBeam(Render3DEvent event, Box anchorBox, SettingColor color, int worldBot, int worldTop) {
        double beamSize = beamWidth.get() / 100.0;
        double centerX  = (anchorBox.minX + anchorBox.maxX) / 2.0;
        double centerZ  = (anchorBox.minZ + anchorBox.maxZ) / 2.0;
        Box beamBox = new Box(
            centerX - beamSize, worldBot, centerZ - beamSize,
            centerX + beamSize, worldTop, centerZ + beamSize);
        event.renderer.box(beamBox, withAlpha(color, 80), color, ShapeMode.Both, 0);
        for (int i = 1; i <= 2; i++) {
            double exp   = beamSize * i * 1.5;
            int    alpha = Math.max(4, 30 / i);
            Box bloom = new Box(
                centerX - beamSize - exp, worldBot, centerZ - beamSize - exp,
                centerX + beamSize + exp, worldTop, centerZ + beamSize + exp);
            event.renderer.box(bloom, withAlpha(color, alpha), withAlpha(color, 0), ShapeMode.Sides, 0);
        }
    }

    private void renderGuardianBeam(Render3DEvent event, Box anchorBox, SettingColor color, int worldBot, int worldTop) {
        if (mc.world == null) return;

        double cx = (anchorBox.minX + anchorBox.maxX) / 2.0;
        double cz = (anchorBox.minZ + anchorBox.maxZ) / 2.0;

        double radius  = guardianBeamRadius.get();
        int    strands = guardianStrands.get();
        double speed   = guardianSpinSpeed.get();

        double rotationRad = (System.currentTimeMillis() % (long)(6000.0 / speed))
                             / (6000.0 / speed) * Math.PI * 2.0;

        RenderCompat.renderGuardianBeam(event, cx, cz, worldBot, worldTop, radius,
            strands, rotationRad, color, guardianStrandAlpha.get());

        int coreAlpha = guardianCoreAlpha.get();
        if (coreAlpha > 0) {
            double coreR = radius * 0.25;
            Box coreBox = new Box(
                cx - coreR, worldBot, cz - coreR,
                cx + coreR, worldTop, cz + coreR);
            event.renderer.box(coreBox,
                withAlpha(color, coreAlpha),
                withAlpha(color, Math.min(255, coreAlpha + 40)),
                ShapeMode.Both, 0);
        }

        if (guardianGlow.get()) {
            double glowR = guardianGlowRadius.get();
            for (int ring = 1; ring <= 2; ring++) {
                double expansion = glowR * ring;
                int    alpha     = Math.max(4, 22 / ring);
                Box bloomBox = new Box(
                    cx - radius - expansion, worldBot, cz - radius - expansion,
                    cx + radius + expansion, worldTop, cz + radius + expansion);
                event.renderer.box(bloomBox,
                    withAlpha(color, alpha),
                    withAlpha(color, 0),
                    ShapeMode.Sides, 0);
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Spectral Registry Helpers
    // ═══════════════════════════════════════════════════════════════════════════

    private void rebuildSpectralRegistry() {
        GlowingRegistry.clear(DungeonAssistant.class);
        spawnerMobGlowingIds.clear();
        if (renderMode.get() != RenderMode.SPECTRAL) return;

        if (mc.world != null && mc.player != null && (trackChestMinecarts.get() || trackAnomalousMinecarts.get())) {
            int  blockRange  = range.get() * 16;
            int  worldHeight = mc.world.getHeight();
            Box  searchBox   = new Box(mc.player.getBlockPos()).expand(blockRange, worldHeight, blockRange);
            for (ChestMinecartEntity minecart : mc.world.getEntitiesByClass(ChestMinecartEntity.class, searchBox, e -> true)) {
                TargetType type = getMinecartType(minecart);
                if (type == TargetType.DISPLACED_CHEST_MINECART && trackAnomalousMinecarts.get()) {
                    GlowingRegistry.add(DungeonAssistant.class, minecart.getId(), toArgb(displacedMinecartColor.get()));
                } else if (type == TargetType.MISROTATED_CHEST_MINECART && trackAnomalousMinecarts.get()) {
                    GlowingRegistry.add(DungeonAssistant.class, minecart.getId(), toArgb(misrotatedMinecartColor.get()));
                } else if (trackChestMinecarts.get()) {
                    GlowingRegistry.add(DungeonAssistant.class, minecart.getId(), toArgb(chestMinecartColor.get()));
                }
            }
        }

        if (trackEndermites.get()) {
            for (EndermiteEntity e : endermiteTargets) {
                if (e.isAlive()) GlowingRegistry.add(DungeonAssistant.class, e.getId(), toArgb(endermiteColor.get()));
            }
        }

        if (trackXpOrbs.get()) {
            for (ExperienceOrbEntity orb : xpOrbTargets) {
                if (orb.isAlive()) GlowingRegistry.add(DungeonAssistant.class, orb.getId(), toArgb(xpOrbColor.get()));
            }
        }

        if (trackSpawnerMobs.get()) {
            for (MobEntity mob : spawnerMobTargets) {
                if (mob.isAlive()) {
                    GlowingRegistry.add(DungeonAssistant.class, mob.getId(), toArgb(spawnerMobColor.get()));
                    spawnerMobGlowingIds.add(mob.getId());
                }
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Bloom & Pulse Rendering
    // ═══════════════════════════════════════════════════════════════════════════

    private void renderBlockHighlight(Render3DEvent event, Box box, SettingColor color, int opacity) {
        if (renderMode.get() == RenderMode.PULSE) {
            renderPulseBox(event, box, color, opacity);
        } else if (opacity > 0 && renderMode.get() == RenderMode.SPECTRAL) {
            event.renderer.box(box, withAlpha(color, spectralBlockFillAlpha.get() * opacity / 255),
                withAlpha(color, 0), ShapeMode.Sides, 0);
        } else {
            if (opacity > 0) renderGlowLayers(event, box, color, opacity);
            event.renderer.box(box, withAlpha(color, 0), color, ShapeMode.Lines, 0);
        }
    }

    private void renderGlowLayers(Render3DEvent event, Box box, SettingColor color) {
        renderGlowLayers(event, box, color, 255);
    }

    private void renderGlowLayers(Render3DEvent event, Box box, SettingColor color, int opacity) {
        int    layers    = glowLayers.get();
        double spread    = glowSpread.get();
        int    baseAlpha = glowBaseAlpha.get();

        for (int i = layers; i >= 1; i--) {
            double expansion  = spread * i;
            int    layerAlpha = Math.max(4, (int) (baseAlpha * (1.0 - (double)(i - 1) / layers)));
            event.renderer.box(
                box.expand(expansion),
                withAlpha(color, layerAlpha * opacity / 255),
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

    private SettingColor pulseColor(SettingColor base) {
        return withAlpha(base, applyPulse(base.a));
    }

    private void renderPulseBox(Render3DEvent event, Box box, SettingColor base) {
        renderPulseBox(event, box, base, 255);
    }

    private void renderPulseBox(Render3DEvent event, Box box, SettingColor base, int opacity) {
        int pa = applyPulse(base.a);
        SettingColor pColor = withAlpha(base, pa);
        int layers = glowLayers.get();
        double spread = glowSpread.get();
        for (int i = layers; opacity > 0 && i >= 1; i--) {
            double expansion = spread * i;
            double taper = 1.0 - ((double)(i - 1) / layers) * 0.6;
            int layerAlpha = Math.max(4, (int)(pa * taper));
            event.renderer.box(box.expand(expansion),
                withAlpha(pColor, layerAlpha * opacity / 255), withAlpha(pColor, 0), ShapeMode.Sides, 0);
        }
        event.renderer.box(box, withAlpha(pColor, pa * opacity / 255 / 3), pColor, ShapeMode.Both, 0);
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Safety
    // ═══════════════════════════════════════════════════════════════════════════

    private boolean performSafetyChecks() {
        if (!autoDisableOnLowHealth.get()) return false;
        boolean hasTotem = mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)
            || mc.player.getMainHandStack().isOf(Items.TOTEM_OF_UNDYING);
        if (hasTotem && mc.player.getHealth() <= lowHealthThreshold.get() * 2) {
            error("Health is critical (%.1f), disabling to prevent totem pop.", mc.player.getHealth());
            toggle();
            return true;
        }
        return false;
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Breaking Logic
    // ═══════════════════════════════════════════════════════════════════════════

    private boolean canContinueBreak(BlockPos pos) {
        if (isBreakingChest) return autoBreak.get() && canInspect(pos);
        return autoBreakSpawners.get() && targets.get(pos) == TargetType.SPAWNER
            && mc.world.getBlockState(pos).isOf(Blocks.SPAWNER) && !awaitingLoot(pos);
    }

    private void updateBreakingLogic() {
        if (blockToBreak != null && !mc.world.getBlockState(blockToBreak).isAir() && !canContinueBreak(blockToBreak)) {
            if (isBreaking) {
                mc.interactionManager.cancelBlockBreaking();
                restoreSlot();
            }
            isBreaking = isBreakingChest = false;
            blockToBreak = null;
            breakDelayTimer = 0;
        }
        if (breakDelayTimer > 0) {
            breakDelayTimer--;
            if (breakDelayTimer == 0) {
                if (blockToBreak != null) {
                    Block targetBlock = mc.world.getBlockState(blockToBreak).getBlock();
                    if (targetBlock == Blocks.CHEST || targetBlock == Blocks.TRAPPED_CHEST || targetBlock == Blocks.SPAWNER || isCopperChestBlock(targetBlock)) {
                        isBreaking = true;
                        isBreakingChest = (targetBlock == Blocks.CHEST || targetBlock == Blocks.TRAPPED_CHEST || isCopperChestBlock(targetBlock));
                        if (silentMode.get()) previousSlot = com.example.addon.utils.MinecraftCompat.selectedSlot(mc.player.getInventory());
                    } else {
                        blockToBreak = null;
                    }
                } else if (entityToBreak != null) {
                    if (entityToBreak instanceof ChestMinecartEntity) {
                        isBreakingEntity = true;
                        if (silentMode.get()) previousSlot = com.example.addon.utils.MinecraftCompat.selectedSlot(mc.player.getInventory());
                    } else {
                        entityToBreak = null;
                    }
                }
            }
        }

        if (isBreaking && blockToBreak != null && !mc.player.isTouchingWater()) {
            Block currentBreakTarget = mc.world.getBlockState(blockToBreak).getBlock();

            boolean blockIsNowAir = mc.world.getBlockState(blockToBreak).isAir();
            boolean done = blockIsNowAir
                || (currentBreakTarget != Blocks.CHEST && currentBreakTarget != Blocks.TRAPPED_CHEST
                        && currentBreakTarget != Blocks.SPAWNER && !isCopperChestBlock(currentBreakTarget))
                || Math.sqrt(mc.player.squaredDistanceTo(blockToBreak.toCenterPos())) > 6;

            if (done) {
                if (isBreakingChest && blockIsNowAir && trackChests.get()) {
                    brokenChestsCount++;
                    info("Chests broken: " + brokenChestsCount);
                }
                isBreaking = false;
                blockToBreak = null;
                isBreakingChest = false;
                mc.interactionManager.cancelBlockBreaking();
                restoreSlot();
            } else {
                if (isBreakingChest) {
                    int axeSlot = findAxe();
                    if (axeSlot != -1) mc.player.getInventory().setSelectedSlot(axeSlot);
                } else {
                    int pickaxeSlot = findPickaxe();
                    if (pickaxeSlot != -1) mc.player.getInventory().setSelectedSlot(pickaxeSlot);
                }
                BlockPos breaking = blockToBreak;
                Rotations.rotate(Rotations.getYaw(breaking), Rotations.getPitch(breaking), () -> {
                    if (!isBreaking || !breaking.equals(blockToBreak) || !canContinueBreak(breaking)) return;
                    mc.interactionManager.updateBlockBreakingProgress(breaking, Direction.UP);
                    mc.player.swingHand(Hand.MAIN_HAND);
                });
            }
        }

        if (isBreakingEntity && entityToBreak != null && !mc.player.isTouchingWater()) {
            boolean gone = !(entityToBreak instanceof ChestMinecartEntity)
                || !entityToBreak.isAlive()
                || mc.player.distanceTo(entityToBreak) > 6;

            if (gone) {
                isBreakingEntity = false;
                entityToBreak = null;
                restoreSlot();
            } else {
                int swordSlot = findSword();
                if (swordSlot != -1) mc.player.getInventory().setSelectedSlot(swordSlot);
                if (mc.player.getAttackCooldownProgress(0f) >= 1.0f) {
                    Rotations.rotate(Rotations.getYaw(entityToBreak), Rotations.getPitch(entityToBreak), () -> {
                        mc.interactionManager.attackEntity(mc.player, entityToBreak);
                        mc.player.swingHand(Hand.MAIN_HAND);
                    });
                }
            }
        }
    }

    private boolean isCopperChestBlock(Block block) {
        String name = Registries.BLOCK.getId(block).getPath();
        return name.contains("copper_chest");
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Container Logic
    // ═══════════════════════════════════════════════════════════════════════════

    private void updateContainerLogic() {
        if (wasAutoOpened && lastOpenedContainer != null && !canInspect(lastOpenedContainer)) {
            resetSoftState();
            return;
        }
        if (interactTimeoutTimer > 0) {
            interactTimeoutTimer--;
            if (interactTimeoutTimer == 0 && wasAutoOpened && mc.currentScreen == null) {
                if (lastOpenedEntity != null)    checkedEntityIds.remove(lastOpenedEntity.getId());
                resetSoftState();
            }
        }

        if (silentOpenPending && mc.currentScreen instanceof HandledScreen
                && !(mc.currentScreen instanceof InventoryScreen)) {

            HandledScreen<?> silentScreen = (HandledScreen<?>) mc.currentScreen;
            int numSlots       = silentScreen.getScreenHandler().slots.size();
            int containerSlots = Math.max(0, numSlots - 36);

            if (containerSlots > 0) {
                boolean anyNonEmpty = false;
                for (int i = 0; i < containerSlots; i++) {
                    if (!silentScreen.getScreenHandler().slots.get(i).getStack().isEmpty()) {
                        anyNonEmpty = true;
                        break;
                    }
                }

                boolean retriesExhausted = silentSlotReadRetryTimer >= SILENT_SLOT_READ_MAX_RETRIES;
                if (anyNonEmpty || retriesExhausted) {
                    rememberInspection();
                    silentFoundWhitelisted = false;
                    for (int i = 0; i < containerSlots; i++) {
                        Item item = silentScreen.getScreenHandler().slots.get(i).getStack().getItem();
                        if (whitelistedItems.get().contains(item)) { silentFoundWhitelisted = true; break; }
                    }
                    pendingBreakCheck = true;
                    mc.player.closeHandledScreen();
                    silentOpenPending = false;
                    silentSlotReadRetryTimer = 0;
                    return;
                } else {
                    silentSlotReadRetryTimer++;
                    return;
                }
            }
        }

        if (pendingBreakCheck && mc.currentScreen == null && !silentOpenPending) {
            pendingBreakCheck = false;
            wasAutoOpened = false;
            hasPlayedSoundForCurrentScreen = false;

            if (!silentFoundWhitelisted) {
                if (autoBreak.get()) {
                    if (lastOpenedContainer != null) {
                        blockToBreak = lastOpenedContainer;
                        isBreakingChest = true;
                        breakDelayTimer = getRandomizedDelay(breakDelay.get());
                    } else if (lastOpenedEntity != null) {
                        entityToBreak = lastOpenedEntity;
                        breakDelayTimer = getRandomizedDelay(breakDelay.get());
                    }
                }
            } else {
                mc.player.playSound(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.0f);
            }
            return;
        }

        if (mc.currentScreen instanceof HandledScreen && !(mc.currentScreen instanceof InventoryScreen)) {
            if (!wasAutoOpened) return;
            if (lastOpenedContainer == null && lastOpenedEntity == null) return;
            if (lastOpenedEntity != null && !(lastOpenedEntity instanceof ChestMinecartEntity)) return;

            HandledScreen<?> screen    = (HandledScreen<?>) mc.currentScreen;
            int numSlots       = screen.getScreenHandler().slots.size();
            int containerSlots = Math.max(0, numSlots - 36);

            if (containerSlots > 0) {
                rememberInspection();
                boolean found = false;
                for (int i = 0; i < containerSlots; i++) {
                    if (whitelistedItems.get().contains(screen.getScreenHandler().slots.get(i).getStack().getItem())) {
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    mc.player.closeHandledScreen();
                    wasAutoOpened = false;
                    if (autoBreak.get()) {
                        if (lastOpenedContainer != null) {
                            blockToBreak = lastOpenedContainer;
                            isBreakingChest = true;
                            breakDelayTimer = getRandomizedDelay(breakDelay.get());
                        } else if (lastOpenedEntity != null) {
                            entityToBreak = lastOpenedEntity;
                            breakDelayTimer = getRandomizedDelay(breakDelay.get());
                        }
                    }
                } else {
                    wasAutoOpened = false;
                    if (!hasPlayedSoundForCurrentScreen) {
                        boolean isChestOrMinecart = lastOpenedEntity != null
                            || (lastOpenedContainer != null
                                && (mc.world.getBlockState(lastOpenedContainer).getBlock() == Blocks.CHEST
                                ||  mc.world.getBlockState(lastOpenedContainer).getBlock() == Blocks.TRAPPED_CHEST
                                ||  isCopperChestBlock(mc.world.getBlockState(lastOpenedContainer).getBlock())));
                        if (isChestOrMinecart) {
                            lootFoundCount++;
                            mc.player.playSound(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.0f);
                            hasPlayedSoundForCurrentScreen = true;
                        }
                    }
                }
            }

        } else if (mc.currentScreen == null && !isBreaking && !isBreakingEntity
                && breakDelayTimer == 0 && !pendingBreakCheck
                && !silentOpenPending && !wasAutoOpened) {

            hasPlayedSoundForCurrentScreen = false;

            if (autoOpen.get() || autoBreakSpawners.get()) {
                if (!activity.enabled() && prioritizeSpawners.get() && autoBreakSpawners.get() && isSpawnerInBreakRange()) {
                    if (runSpawnerCheck()) return;
                    if (autoOpen.get() && runMinecartCheck()) return;
                    if (autoOpen.get() && runChestCheck()) return;
                } else {
                    if (autoOpen.get() && runMinecartCheck()) return;
                    if (autoOpen.get() && runChestCheck()) return;
                    if (autoBreakSpawners.get() && runSpawnerCheck()) return;
                }
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Scanning Logic
    // ═══════════════════════════════════════════════════════════════════════════

    private void resetLootTargets() {
        targets.entrySet().removeIf(e -> e.getValue() == TargetType.CHEST || e.getValue() == TargetType.SPAWNER);
        scannedChunks.clear();
        activeSpawners.clear();
        spawnerTorches.clear();
        spawnerRefresh = 0;
    }

    private void updateLootTargets(int x, int y, int z) {
        for (Room room : activity.rooms(mc.world)) {
            var c = room.center();
            targets.remove(new BlockPos(c.x(), c.y(), c.z()), TargetType.SPAWNER);
            for (var p : room.chests()) targets.remove(new BlockPos(p.x(), p.y(), p.z()), TargetType.CHEST);
        }
        double rangeSq = Math.pow(range.get() * 16, 2);
        activity.tick(mc.world, scannedChunks, cp -> mc.world.getChunkManager().isChunkLoaded(cp.x, cp.z),
            this::scanActivity, this::evidenceCell, this::routeEvidenceCell, p -> inHorizontalRange(p.x(), p.z(), rangeSq),
            p -> evidenceCell(p.x(), p.y(), p.z()) == Cell.SPAWNER
                && !mobsAtSpawner(new BlockPos(p.x(), p.y(), p.z())).isEmpty(),
            p -> StorageHighlights.INSTANCE.containerKey(new BlockPos(p.x(), p.y(), p.z())), x, y, z,
            meteordevelopment.meteorclient.systems.modules.Modules.get().get(Tunnelers.class).dungeonDetections());
        Set<BlockPos> sources = new HashSet<>();
        for (Room room : activity.rooms(mc.world)) {
            if (trackChests.get()) {
                for (var p : room.chests()) targets.put(new BlockPos(p.x(), p.y(), p.z()), TargetType.CHEST);
            }
            var c = room.center();
            if ((trackSpawners.get() || trackSpawnerMobs.get() || autoBreakSpawners.get())
                && inHorizontalRange(c.x(), c.z(), rangeSq) && activityCell(c.x(), c.y(), c.z()) == Cell.SPAWNER) {
                BlockPos pos = new BlockPos(c.x(), c.y(), c.z());
                targets.put(pos, TargetType.SPAWNER);
                if (showNearbyTorches()) sources.add(pos);
            }
        }
        if (!sources.equals(torchSources)) {
            torchSources.clear();
            torchSources.addAll(sources);
            spawnerRefresh = 0;
        }
    }

    private void updateScanningLogic() {
        if (mc.world.getRegistryKey() == null) return;

        if (dimensionChangeCooldown > 0) { dimensionChangeCooldown--; return; }

        String currDim = mc.world.getRegistryKey().getValue().toString();
        if (!currDim.equals(lastDimension)) {
            dimensionChangeCooldown = DIMENSION_CHANGE_COOLDOWN_TICKS;
            lastDimension = currDim;
            resetScanningState();
            return;
        }

        BlockPos playerPos    = mc.player.getBlockPos();
        int      centerChunkX = playerPos.getX() >> 4;
        int      centerChunkZ = playerPos.getZ() >> 4;

        cleanupDistantTargets(playerPos);
        scanChestMinecarts();
        pruneBlockTargets();
        scanNewChunks(centerChunkX, centerChunkZ);
        nearbyMobs.clear();
        if (activity.enabled() && "minecraft:overworld".equals(lastDimension)) {
            updateLootTargets(playerPos.getX(), playerPos.getY(), playerPos.getZ());
        }
        scanEndermites();
        scanXpOrbs();
        if (spawnerRefresh-- <= 0) {
            spawnerRefresh = 19;
            recognizedRooms.clear();
            scanSpawnerTorches();
        }
        scanSpawnerMobs();
        pruneCheckedEntityIds();
        pruneCheckedContainers();
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Auto-Open Helpers
    // ═══════════════════════════════════════════════════════════════════════════

    private boolean isSpawnerInBreakRange() {
        double rangeSq = Math.pow(spawnerBreakRange.get(), 2);
        for (Map.Entry<BlockPos, TargetType> entry : targets.entrySet()) {
            if (entry.getValue() == TargetType.SPAWNER
                    && entry.getKey().getSquaredDistance(com.example.addon.utils.MinecraftCompat.position(mc.player)) <= rangeSq) return true;
        }
        return false;
    }

    private boolean runSpawnerCheck() {
        if (!autoBreakSpawners.get() || areMobsNearby()) return false;

        BlockPos bestPos   = null;
        double   minDistSq = Double.MAX_VALUE;
        double   rangeSq   = Math.pow(spawnerBreakRange.get(), 2);

        for (Map.Entry<BlockPos, TargetType> entry : targets.entrySet()) {
            if (entry.getValue() == TargetType.SPAWNER) {
                double distSq = entry.getKey().getSquaredDistance(com.example.addon.utils.MinecraftCompat.position(mc.player));
                if (distSq <= rangeSq && distSq < minDistSq && !awaitingLoot(entry.getKey())) {
                    minDistSq = distSq;
                    bestPos = entry.getKey();
                }
            }
        }

        if (bestPos == null) return false;
        blockToBreak    = bestPos;
        isBreakingChest = false;
        breakDelayTimer = getRandomizedDelay(spawnerBreakDelay.get());
        return true;
    }

    private boolean areMobsNearby() {
        if (mc.player == null || mc.world == null) return false;
        double radius = spawnerBreakRange.get();
        return !mc.world.getEntitiesByClass(HostileEntity.class,
            new Box(mc.player.getBlockPos()).expand(radius), Entity::isAlive).isEmpty();
    }

    private boolean runMinecartCheck() {
        if (!trackChestMinecarts.get() && !trackAnomalousMinecarts.get()) return false;

        List<ChestMinecartEntity> minecarts = mc.world.getEntitiesByClass(
            ChestMinecartEntity.class,
            new Box(mc.player.getBlockPos()).expand(4.5),
            e -> !checkedEntityIds.contains(e.getId())
        );
        if (minecarts.isEmpty()) return false;

        minecarts.sort(Comparator.comparingDouble(e -> mc.player.squaredDistanceTo(e)));
        ChestMinecartEntity cart = minecarts.get(0);
        if (mc.player.distanceTo(cart) > 4.5) return false;

        lastOpenedEntity    = cart;
        lastOpenedContainer = null;
        checkedEntityIds.add(cart.getId());
        wasAutoOpened        = true;
        interactTimeoutTimer = INTERACT_TIMEOUT_TICKS;

        Rotations.rotate(Rotations.getYaw(cart), Rotations.getPitch(cart), () -> {
            mc.interactionManager.interactEntity(mc.player, cart, Hand.MAIN_HAND);
            mc.player.swingHand(Hand.MAIN_HAND);
        });
        return true;
    }

    private boolean awaitingLoot(BlockPos spawner) {
        if (!activity.enabled() || !autoOpen.get() || !trackChests.get()) return false;
        return DungeonActivity.awaitingLoot(activity.rooms(mc.world),
            new Point(spawner.getX(), spawner.getY(), spawner.getZ()), p -> {
                BlockPos pos = new BlockPos(p.x(), p.y(), p.z());
                return !checkedContainers.contains(pos) && canInspect(pos);
            });
    }

    private boolean canInspect(BlockPos pos) {
        if (!trackChests.get() || targets.get(pos) != TargetType.CHEST
            || !mc.world.getChunkManager().isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) return false;
        Block block = mc.world.getBlockState(pos).getBlock();
        if (!validateBlockType(block, TargetType.CHEST) || localEdits.get(pos) == block) return false;
        BlockPos partner = StorageHighlights.INSTANCE.adjacentChest(pos);
        return partner == null || localEdits.get(partner) != block;
    }

    private boolean runChestCheck() {
        if (!trackChests.get()) return false;

        List<BlockPos> nearbyChests = targets.entrySet().stream()
            .filter(e -> e.getValue() == TargetType.CHEST)
            .map(Map.Entry::getKey)
            .filter(pos -> !checkedContainers.contains(pos))
            .filter(pos -> Math.sqrt(pos.getSquaredDistance(com.example.addon.utils.MinecraftCompat.position(mc.player))) <= 4.5)
            .filter(this::canInspect)
            .sorted(Comparator.comparingDouble(pos -> pos.getSquaredDistance(com.example.addon.utils.MinecraftCompat.position(mc.player))))
            .toList();

        if (nearbyChests.isEmpty()) return false;

        BlockPos pos   = nearbyChests.get(0);

        lastOpenedContainer  = pos;
        lastOpenedEntity     = null;
        wasAutoOpened        = true;
        interactTimeoutTimer = INTERACT_TIMEOUT_TICKS;

        Rotations.rotate(Rotations.getYaw(pos), Rotations.getPitch(pos), () -> {
            if (!wasAutoOpened || !pos.equals(lastOpenedContainer) || !canInspect(pos)) return;
            BlockHitResult hit = new BlockHitResult(Vec3d.ofCenter(pos), Direction.UP, pos, false);
            mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);
            mc.player.swingHand(Hand.MAIN_HAND);
        });
        return true;
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Scanning
    // ═══════════════════════════════════════════════════════════════════════════

    private void resetScanningState() {
        activity.clear();
        targets.clear();
        scannedChunks.clear();
        checkedContainers.clear();
        checkedEntityIds.clear();
        notifiedAnomalousMinecarts.clear();
        GlowingRegistry.clear(DungeonAssistant.class);
        activeSpawners.clear();
    }

    private void scanEndermites() {
        endermiteTargets.clear();
        if (!trackEndermites.get() || mc.world == null || mc.player == null) {
            notifiedEndermites.clear();
            return;
        }
        if (!mc.world.getRegistryKey().getValue().toString().equals("minecraft:overworld")) {
            notifiedEndermites.clear();
            return;
        }

        boolean isSpectral = renderMode.get() == RenderMode.SPECTRAL;
        int    blockRange = range.get() * 16;
        Box    searchBox  = new Box(mc.player.getBlockPos()).expand(blockRange);
        Set<Integer> currentIds = new HashSet<>();

        for (EndermiteEntity endermite : mc.world.getEntitiesByClass(EndermiteEntity.class, searchBox, e -> true)) {
            endermiteTargets.add(endermite);
            currentIds.add(endermite.getId());

            if (isSpectral) {
                GlowingRegistry.add(DungeonAssistant.class, endermite.getId(), toArgb(endermiteColor.get()));
            } else {
                GlowingRegistry.remove(DungeonAssistant.class, endermite.getId());
            }

            if (notifiedEndermites.add(endermite.getId())) {
                info("Endermite Detected, Beam created");
                mc.player.playSound(SoundEvents.ENTITY_ENDERMITE_AMBIENT, 1.0f, 1.0f);
            }
        }
        notifiedEndermites.retainAll(currentIds);
    }

    private void scanXpOrbs() {
        xpOrbTargets.clear();
        if (!trackXpOrbs.get() || mc.world == null || mc.player == null) return;

        boolean isSpectral = renderMode.get() == RenderMode.SPECTRAL;
        int blockRange = range.get() * 16;
        Box searchBox = new Box(mc.player.getBlockPos()).expand(blockRange);

        for (ExperienceOrbEntity orb : mc.world.getEntitiesByClass(ExperienceOrbEntity.class, searchBox, e -> true)) {
            xpOrbTargets.add(orb);
            if (isSpectral) {
                GlowingRegistry.add(DungeonAssistant.class, orb.getId(), toArgb(xpOrbColor.get()));
            } else {
                GlowingRegistry.remove(DungeonAssistant.class, orb.getId());
            }
        }
    }

    private void scanSpawnerTorches() {
        spawnerTorches.clear();
        if (!showNearbyTorches()) return;

        for (Map.Entry<BlockPos, TargetType> entry : targets.entrySet()) {
            if (entry.getValue() != TargetType.SPAWNER) continue;
            BlockPos spawnerPos = entry.getKey();
            if (!mc.world.getChunkManager().isChunkLoaded(spawnerPos.getX() >> 4, spawnerPos.getZ() >> 4)) continue;

            for (int x = -5; x <= 5; x++) {
                for (int y = -5; y <= 5; y++) {
                    for (int z = -5; z <= 5; z++) {
                        BlockPos pos = spawnerPos.add(x, y, z);
                        if (!mc.world.getChunkManager().isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) continue;
                        Block    b   = mc.world.getBlockState(pos).getBlock();
                        if (b == Blocks.TORCH || b == Blocks.WALL_TORCH
                                || b == Blocks.SOUL_TORCH || b == Blocks.SOUL_WALL_TORCH) {
                            spawnerTorches.add(pos);
                        }
                    }
                }
            }
        }
    }

    private List<MobEntity> mobsAtSpawner(BlockPos pos) {
        return nearbyMobs.computeIfAbsent(pos, p -> mc.world.getEntitiesByClass(MobEntity.class, new Box(p).expand(5),
            mob -> mob.isAlive() && p.getSquaredDistance(com.example.addon.utils.MinecraftCompat.position(mob)) <= 25));
    }

    private void scanSpawnerMobs() {
        spawnerMobTargets.clear();
        if (!trackSpawnerMobs.get() || mc.world == null || mc.player == null) {
            notifiedSpawnerMobs.clear();
            activeSpawners.clear();
            for (Integer id : spawnerMobGlowingIds) {
                GlowingRegistry.remove(DungeonAssistant.class, id);
            }
            spawnerMobGlowingIds.clear();
            return;
        }

        boolean isSpectral = renderMode.get() == RenderMode.SPECTRAL;
        Set<Integer> currentIds = new HashSet<>();
        Set<BlockPos> spawnerPositions = new HashSet<>();

        for (Map.Entry<BlockPos, TargetType> entry : targets.entrySet()) {
            if (entry.getValue() == TargetType.SPAWNER) {
                spawnerPositions.add(entry.getKey());
            }
        }

        Set<Integer> newGlowingIds = new HashSet<>();
        Set<BlockPos> newActiveSpawners = new HashSet<>();

        for (BlockPos spawnerPos : spawnerPositions) {
            var mobs = mobsAtSpawner(spawnerPos);
            for (MobEntity mob : mobs) {
                spawnerMobTargets.add(mob);
                currentIds.add(mob.getId());
                if (isSpectral) {
                    GlowingRegistry.add(DungeonAssistant.class, mob.getId(), toArgb(spawnerMobColor.get()));
                    newGlowingIds.add(mob.getId());
                }
                if (notifiedSpawnerMobs.add(mob.getId())) info("§cMob activity detected near a spawner!");
            }
            
            if (!mobs.isEmpty()) {
                if (activity.enabled() || ("minecraft:overworld".equals(lastDimension) && recognizedRooms.computeIfAbsent(spawnerPos,
                    p -> DungeonActivity.recognizedSpawner(this::activityCell, p.getX(), p.getY(), p.getZ())))) {
                    newActiveSpawners.add(spawnerPos);
                    continue;
                }
                if (!trackChests.get()) continue;
                boolean hasChestNearby = false;
                double chestRadiusSq = Math.pow(spawnerChestRadius.get(), 2);
                
                for (Map.Entry<BlockPos, TargetType> targetEntry : targets.entrySet()) {
                    if (targetEntry.getValue() == TargetType.CHEST) {
                        if (spawnerPos.getSquaredDistance(targetEntry.getKey()) <= chestRadiusSq) {
                            hasChestNearby = true;
                            break;
                        }
                    }
                }
                
                if (hasChestNearby) {
                    newActiveSpawners.add(spawnerPos);
                }
            }
        }

        // Action Bar Notification Logic
        if (!newActiveSpawners.isEmpty()) {
            if (spawnerActionBarCooldown <= 0) {
                Text message = Text.literal("⚠ Active Spawner Detected!").formatted(Formatting.RED, Formatting.BOLD);
                mc.player.sendMessage(message, true); // true sends it to the action bar (above hotbar)
                
                float volume = spawnerAlertVolume.get().floatValue();
                mc.player.playSound(SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), volume, 0.5f); // Low pitch pling
                
                spawnerActionBarCooldown = 60; // 3 seconds (20 ticks * 3)
            } else {
                spawnerActionBarCooldown--;
            }
        } else {
            spawnerActionBarCooldown = 0; // Reset instantly when clear
        }

        notifiedSpawnerMobs.retainAll(currentIds);

        activeSpawners.clear();
        activeSpawners.addAll(newActiveSpawners);

        // Cleanup old glowing IDs
        if (isSpectral) {
            for (Integer id : spawnerMobGlowingIds) {
                if (!newGlowingIds.contains(id)) {
                    GlowingRegistry.remove(DungeonAssistant.class, id);
                }
            }
            spawnerMobGlowingIds.clear();
            spawnerMobGlowingIds.addAll(newGlowingIds);
        } else {
            for (Integer id : spawnerMobGlowingIds) {
                GlowingRegistry.remove(DungeonAssistant.class, id);
            }
            spawnerMobGlowingIds.clear();
        }
    }

    private void scanNewChunks(int centerChunkX, int centerChunkZ) {
        int r   = range.get();
        int rSq = r * r;

        scannedChunks.removeIf(cp -> {
            int dx = cp.x - centerChunkX;
            int dz = cp.z - centerChunkZ;
            return dx * dx + dz * dz > rSq;
        });

        int chunksScanned = 0;
        int limit = 10;

        outer:
        for (int d = 0; d <= r; d++) {
            int minX = -d, maxX = d, minZ = -d, maxZ = d;

            for (int x = minX; x <= maxX; x++) {
                if (processChunk(centerChunkX + x, centerChunkZ + minZ, rSq, centerChunkX, centerChunkZ)) chunksScanned++;
                if (chunksScanned >= limit) break outer;
                if (minZ != maxZ) {
                    if (processChunk(centerChunkX + x, centerChunkZ + maxZ, rSq, centerChunkX, centerChunkZ)) chunksScanned++;
                    if (chunksScanned >= limit) break outer;
                }
            }

            for (int z = minZ + 1; z < maxZ; z++) {
                if (processChunk(centerChunkX + minX, centerChunkZ + z, rSq, centerChunkX, centerChunkZ)) chunksScanned++;
                if (chunksScanned >= limit) break outer;
                if (minX != maxX) {
                    if (processChunk(centerChunkX + maxX, centerChunkZ + z, rSq, centerChunkX, centerChunkZ)) chunksScanned++;
                    if (chunksScanned >= limit) break outer;
                }
            }
        }
    }

    private boolean processChunk(int cx, int cz, int rSq, int centerChunkX, int centerChunkZ) {
        int dx = cx - centerChunkX, dz = cz - centerChunkZ;
        if (dx * dx + dz * dz > rSq) return false;

        ChunkPos cp = new ChunkPos(cx, cz);
        if (scannedChunks.contains(cp)) return false;
        if (!mc.world.getChunkManager().isChunkLoaded(cx, cz)) return false;

        scanChunk(mc.world.getChunk(cx, cz));
        scanBlockEntitiesInChunk(mc.world.getChunk(cx, cz));
        scannedChunks.add(cp);
        if (activity.enabled() && "minecraft:overworld".equals(lastDimension)) activity.discover(mc.world, cp);
        return true;
    }

    private List<Room> scanActivity(ChunkPos cp) {
        WorldChunk chunk = mc.world.getChunk(cp.x, cp.z);
        ChunkSection[] sections = chunk.getSectionArray();
        List<Room> rooms = new ArrayList<>();
        for (int i = 0; i < sections.length; i++) {
            int bottom = (chunk.getBottomSectionCoord() + i) * 16;
            if (bottom >= dungeonYLevel.get()) break;
            ChunkSection section = sections[i];
            if (section == null || !section.hasAny(s -> s.isOf(Blocks.MOSSY_COBBLESTONE) || s.isOf(Blocks.COBBLESTONE))) continue;
            DungeonActivity.scanSection((x, y, z) -> {
                Block block = section.getBlockState(x, y, z).getBlock();
                return block == Blocks.MOSSY_COBBLESTONE || block == Blocks.COBBLESTONE;
            }, this::evidenceCell, cp.x << 4, bottom, dungeonYLevel.get(), cp.z << 4, rooms);
        }
        return rooms;
    }

    private Cell evidenceCell(int x, int y, int z) {
        return evidenceCell(x, y, z, true);
    }

    private Cell routeEvidenceCell(int x, int y, int z) {
        return evidenceCell(x, y, z, false);
    }

    private Cell evidenceCell(int x, int y, int z, boolean limitY) {
        Cell cell = activityCell(x, y, z, limitY);
        if (cell == Cell.UNKNOWN || cell == Cell.CHEST || localEdits.isEmpty() || !activity.ignoreOwnEdits()) return cell;
        BlockPos pos = new BlockPos(x, y, z);
        Block expected = localEdits.get(pos);
        if (expected == null) return cell;
        if (mc.world.getBlockState(pos).getBlock() == expected) return Cell.LOCAL_EDIT;
        localEdits.remove(pos);
        return cell;
    }

    private Cell activityCell(int x, int y, int z) {
        return activityCell(x, y, z, true);
    }

    private Cell activityCell(int x, int y, int z, boolean limitY) {
        if (limitY && y > dungeonYLevel.get() || y < mc.world.getBottomY() || y >= mc.world.getBottomY() + mc.world.getHeight()
            || !mc.world.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) return Cell.UNKNOWN;
        BlockPos pos = new BlockPos(x, y, z);
        BlockState state = mc.world.getBlockState(pos);
        Block block = state.getBlock();
        if (state.isAir()) return Cell.AIR;
        if (block == Blocks.COBBLESTONE) return Cell.COBBLE;
        if (block == Blocks.MOSSY_COBBLESTONE) return Cell.MOSSY;
        if (block == Blocks.SPAWNER) return Cell.SPAWNER;
        if (state.hasBlockEntity() && validateBlockType(block, TargetType.CHEST)) return Cell.CHEST;
        if (block == Blocks.ENDER_CHEST) return Cell.ENDER_CHEST;
        if (block == Blocks.LADDER) return Cell.LADDER;
        if (isActivityLight(block) && state.getLuminance() > 0
            && mc.world.getLightLevel(net.minecraft.world.LightType.BLOCK, pos) > 0) return Cell.TORCH;
        if (block == Blocks.DIRT || block == Blocks.NETHERRACK || block == Blocks.COBBLED_DEEPSLATE) return Cell.FILL;
        if (block == Blocks.HOPPER) return Cell.HOPPER;
        if (isActivityUtility(block)) return Cell.PLAYER_BLOCK;
        if (block == Blocks.WATER) return Cell.WATER;
        return state.isSolidBlock(mc.world, pos) ? Cell.SOLID : Cell.OTHER;
    }

    private static boolean isActivityLight(Block block) {
        return block == Blocks.TORCH || block == Blocks.WALL_TORCH || block == Blocks.SOUL_TORCH
            || block == Blocks.SOUL_WALL_TORCH || block == Blocks.REDSTONE_TORCH || block == Blocks.REDSTONE_WALL_TORCH
            || block == Blocks.LANTERN || block == Blocks.SOUL_LANTERN || block == Blocks.GLOWSTONE
            || block == Blocks.SEA_LANTERN || block == Blocks.SHROOMLIGHT || block == Blocks.REDSTONE_LAMP
            || block == Blocks.END_ROD || block == Blocks.CAMPFIRE || block == Blocks.SOUL_CAMPFIRE
            || block instanceof net.minecraft.block.CandleBlock || block instanceof net.minecraft.block.CandleCakeBlock;
    }

    private static boolean isActivityUtility(Block block) {
        return block == Blocks.CRAFTING_TABLE || block == Blocks.FURNACE || block == Blocks.BLAST_FURNACE
            || block == Blocks.SMOKER || block == Blocks.BARREL || block == Blocks.BREWING_STAND
            || block == Blocks.DISPENSER || block == Blocks.DROPPER || block == Blocks.ANVIL
            || block == Blocks.CHIPPED_ANVIL || block == Blocks.DAMAGED_ANVIL || block == Blocks.ENCHANTING_TABLE
            || block == Blocks.SMITHING_TABLE || block == Blocks.CARTOGRAPHY_TABLE || block == Blocks.STONECUTTER
            || block == Blocks.LOOM || block == Blocks.GRINDSTONE || block == Blocks.LECTERN
            || block == Blocks.CRAFTER || block == Blocks.CHISELED_BOOKSHELF || block == Blocks.DECORATED_POT
            || block == Blocks.JUKEBOX || block == Blocks.NOTE_BLOCK || block == Blocks.BEACON
            || block instanceof net.minecraft.block.BedBlock || block instanceof net.minecraft.block.ShulkerBoxBlock;
    }

    private void scanChunk(WorldChunk chunk) {
        if (mc.world == null) return;

        boolean isOverworld = "minecraft:overworld".equals(lastDimension);
        boolean doCustomBlocks = scanCustomBlocks.get() && !filterBlocks.get().isEmpty() && isOverworld;
        boolean doMisrotated   = trackMisrotatedDeepslate.get() && isOverworld;
        boolean doLowY         = trackLowYStoneDirt.get();
        if (!doCustomBlocks && !doMisrotated && !doLowY) return;

        int          maxY     = dungeonYLevel.get(); 
        List<Block>  filter   = doCustomBlocks ? filterBlocks.get() : List.of();
        ChunkSection[] sections = chunk.getSectionArray();

        ChunkPos currentChunkPos = chunk.getPos();

        for (int i = 0; i < sections.length; i++) {
            ChunkSection section = sections[i];
            if (section == null || section.isEmpty()) continue;

            int sectionY    = chunk.getBottomSectionCoord() + i;
            int sectionMinY = sectionY * 16;
            int sectionMaxY = sectionMinY + 16;
            if (sectionMinY > maxY) continue;

            for (int x = 0; x < 16; x++) {
                for (int y = 0; y < 16; y++) {
                    int worldY = sectionMinY + y;
                    if (worldY > maxY) continue;

                    for (int z = 0; z < 16; z++) {
                        BlockState state    = section.getBlockState(x, y, z);
                        Block      block    = state.getBlock();
                        BlockPos   blockPos = new BlockPos((currentChunkPos.x << 4) + x, worldY, (currentChunkPos.z << 4) + z);

                        if (doCustomBlocks && filter.contains(block) && !(activity.enabled()
                            && (block == Blocks.SPAWNER || validateBlockType(block, TargetType.CHEST))))
                            targets.put(blockPos, TargetType.CUSTOM_BLOCK);
                        if (doMisrotated && block == Blocks.DEEPSLATE
                                && state.contains(Properties.AXIS)
                                && state.get(Properties.AXIS) != Axis.Y) {
                            targets.put(blockPos, TargetType.MISROTATED_DEEPSLATE);
                        }

                        if (doLowY && worldY < lowYLevel.get()) {
                            if (block == Blocks.STONE || block == Blocks.DIRT) {
                                targets.put(blockPos, TargetType.LOW_Y_STONE_DIRT);
                            }
                        }
                    }
                }
            }
        }
    }

    private void scanBlockEntitiesInChunk(WorldChunk chunk) {
        if (activity.enabled()) return;
        int maxY = dungeonYLevel.get(); 

        for (BlockEntity be : chunk.getBlockEntities().values()) {
            BlockPos pos = be.getPos();
            if (pos.getY() > maxY) continue;

            if ((trackSpawners.get() || trackSpawnerMobs.get() || autoBreakSpawners.get()) && be instanceof MobSpawnerBlockEntity) {
                targets.put(pos, TargetType.SPAWNER);
            } else if (trackChests.get()) {
                Block block = mc.world.getBlockState(pos).getBlock();
                if (block == Blocks.CHEST || block == Blocks.TRAPPED_CHEST || isCopperChestBlock(block)) targets.put(pos, TargetType.CHEST);
            }
        }
    }

    private TargetType getMinecartType(ChestMinecartEntity cart) {
        Vec3d exactPos = com.example.addon.utils.MinecraftCompat.position(cart);
        BlockPos blockPos = cart.getBlockPos();

        // Check for flowing water within 1 block radius
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -1; z <= 1; z++) {
                    FluidState fluidState = mc.world.getFluidState(blockPos.add(x, y, z));
                    if (fluidState.isOf(Fluids.FLOWING_WATER)) {
                        return TargetType.CHEST_MINECART; // Ignore displacement if caused by water
                    }
                }
            }
        }

        boolean isDisplaced = false;
        BlockState stateAtPos = mc.world.getBlockState(blockPos);
        
        if (!stateAtPos.isAir() && !stateAtPos.getCollisionShape(mc.world, blockPos).isEmpty() && !(stateAtPos.getBlock() instanceof AbstractRailBlock)) {
            isDisplaced = true;
        } else {
            double closestCenterX = blockPos.getX() + 0.5;
            double closestCenterZ = blockPos.getZ() + 0.5;
            double offsetX = Math.abs(exactPos.x - closestCenterX);
            double offsetZ = Math.abs(exactPos.z - closestCenterZ);
            
            if (offsetX > 0.1 || offsetZ > 0.1) {
                isDisplaced = true;
            }
            
            if (!isDisplaced) {
                boolean hasRail = false;
                for (int y = 0; y >= -1; y--) {
                    if (mc.world.getBlockState(blockPos.add(0, y, 0)).getBlock() instanceof AbstractRailBlock) {
                        hasRail = true;
                        break;
                    }
                }
                if (!hasRail) {
                    isDisplaced = true;
                }
            }
        }
        if (isDisplaced) return TargetType.DISPLACED_CHEST_MINECART;

        float yaw = ((cart.getYaw() % 360) + 360) % 360;
        float remainder = yaw % 90;
        boolean isMisrotated = remainder > 5.0f && remainder < 85.0f;
        if (isMisrotated) return TargetType.MISROTATED_CHEST_MINECART;

        return TargetType.CHEST_MINECART;
    }

    private void scanChestMinecarts() {
        if (!trackChestMinecarts.get() && !trackAnomalousMinecarts.get()) return;

        boolean isSpectral  = renderMode.get() == RenderMode.SPECTRAL;
        int     blockRange  = range.get() * 16;
        int     worldHeight = mc.world.getHeight();
        Box     searchBox   = new Box(mc.player.getBlockPos()).expand(blockRange, worldHeight, blockRange);

        Set<BlockPos> currentPositions = new HashSet<>();
        for (ChestMinecartEntity minecart : mc.world.getEntitiesByClass(ChestMinecartEntity.class, searchBox, entity -> true)) {
            BlockPos pos = minecart.getBlockPos();
            currentPositions.add(pos);

            TargetType type = getMinecartType(minecart);
            TargetType targetType = null;
            int color = 0;

            if (type == TargetType.DISPLACED_CHEST_MINECART && trackAnomalousMinecarts.get()) {
                targetType = TargetType.DISPLACED_CHEST_MINECART;
                color = toArgb(displacedMinecartColor.get());
            } else if (type == TargetType.MISROTATED_CHEST_MINECART && trackAnomalousMinecarts.get()) {
                targetType = TargetType.MISROTATED_CHEST_MINECART;
                color = toArgb(misrotatedMinecartColor.get());
            } else if (trackChestMinecarts.get()) {
                targetType = TargetType.CHEST_MINECART;
                color = toArgb(chestMinecartColor.get());
            }

            if (targetType != null) {
                targets.put(pos, targetType);
                
                if (isSpectral) GlowingRegistry.add(DungeonAssistant.class, minecart.getId(), color);
                else GlowingRegistry.remove(DungeonAssistant.class, minecart.getId());

                if (targetType == TargetType.DISPLACED_CHEST_MINECART || targetType == TargetType.MISROTATED_CHEST_MINECART) {
                    if (notifiedAnomalousMinecarts.add(minecart.getId())) {
                        if (targetType == TargetType.DISPLACED_CHEST_MINECART) {
                            info("§bDisplaced minecart detected!");
                        } else {
                            info("§5Misrotated minecart detected!");
                        }
                        mc.player.playSound(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 0.5f);
                    }
                }
            }
        }

        targets.entrySet().removeIf(entry ->
            (entry.getValue() == TargetType.CHEST_MINECART || entry.getValue() == TargetType.MISROTATED_CHEST_MINECART || entry.getValue() == TargetType.DISPLACED_CHEST_MINECART) 
            && !currentPositions.contains(entry.getKey())
        );
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Pruning
    // ═══════════════════════════════════════════════════════════════════════════

    private void pruneBlockTargets() {
        if (mc.world == null || mc.player == null) return;

        Set<BlockPos> toRemove = new HashSet<>();
        Set<ChunkPos> chunksToRescan = new HashSet<>();

        for (Map.Entry<BlockPos, TargetType> entry : targets.entrySet()) {
            TargetType type = entry.getValue();
            if (type == TargetType.CHEST_MINECART || type == TargetType.MISROTATED_CHEST_MINECART || type == TargetType.DISPLACED_CHEST_MINECART) continue;

            BlockPos pos = entry.getKey();
            int chunkX = pos.getX() >> 4;
            int chunkZ = pos.getZ() >> 4;

            if (mc.world.getChunkManager().isChunkLoaded(chunkX, chunkZ)) {
                Block currentBlock = mc.world.getBlockState(pos).getBlock();
                if (mc.world.getBlockState(pos).isAir() || !validateBlockType(currentBlock, type)) {
                    toRemove.add(pos);
                }
            } else {
                chunksToRescan.add(new ChunkPos(chunkX, chunkZ));
            }
        }

        for (BlockPos pos : toRemove) {
            targets.remove(pos);
        }

        if (!chunksToRescan.isEmpty()) {
            scannedChunks.removeAll(chunksToRescan);
        }
    }

    private void pruneCheckedEntityIds() {
        if (checkedEntityIds.isEmpty() && notifiedAnomalousMinecarts.isEmpty()) return;
        Set<Integer> liveIds = new HashSet<>();
        for (ChestMinecartEntity e : mc.world.getEntitiesByClass(
                ChestMinecartEntity.class, new Box(mc.player.getBlockPos()).expand(range.get() * 16), Entity::isAlive)) {
            liveIds.add(e.getId());
        }
        checkedEntityIds.retainAll(liveIds);
        notifiedAnomalousMinecarts.retainAll(liveIds);
    }

    private void pruneCheckedContainers() {
        if (checkedContainers.isEmpty()) return;
        checkedContainers.removeIf(pos -> mc.world.getChunkManager().isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)
            && !validateBlockType(mc.world.getBlockState(pos).getBlock(), TargetType.CHEST));
    }

    private void cleanupDistantTargets(BlockPos playerPos) {
        int cleanupRangeSq = (int) Math.pow(range.get() * 16 + 32, 2);

        targets.entrySet().removeIf(entry -> {
            BlockPos pos = entry.getKey();
            double   dx  = pos.getX() - playerPos.getX();
            double   dz  = pos.getZ() - playerPos.getZ();

            if (dx * dx + dz * dz > cleanupRangeSq) {
                scannedChunks.remove(new ChunkPos(pos.getX() >> 4, pos.getZ() >> 4));
                return true;
            }
            return false;
        });
    }

    private void rememberInspection() {
        if (lastOpenedContainer == null) return;
        checkedContainers.add(lastOpenedContainer);
        BlockPos partner = StorageHighlights.INSTANCE.adjacentChest(lastOpenedContainer);
        if (partner != null) checkedContainers.add(partner);
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Render Helpers
    // ═══════════════════════════════════════════════════════════════════════════

    private Box getMinecartChestBox(ChestMinecartEntity minecart) {
        Box    entityBox = minecart.getBoundingBox();
        double chestSize = 14.0 / 16.0;
        double xPadding  = (entityBox.getLengthX() - chestSize) / 2.0;
        double zPadding  = (entityBox.getLengthZ() - chestSize) / 2.0;
        double chestHeight = 10.0 / 16.0;
        double minY      = entityBox.maxY - chestHeight;
        return new Box(
            entityBox.minX + xPadding, minY,           entityBox.minZ + zPadding,
            entityBox.maxX - xPadding, entityBox.maxY, entityBox.maxZ - zPadding
        );
    }

    private Box createPaddedBox(BlockPos pos) {
        return new Box(pos.getX(), pos.getY(), pos.getZ(),
            pos.getX() + 1.0, pos.getY() + 1.0, pos.getZ() + 1.0);
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Color Helpers
    // ═══════════════════════════════════════════════════════════════════════════

    private SettingColor withAlpha(SettingColor color, int alpha) {
        return new SettingColor(color.r, color.g, color.b, Math.min(255, Math.max(0, alpha)));
    }

    private int toArgb(SettingColor c) {
        return (c.a << 24) | (c.r << 16) | (c.g << 8) | c.b;
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Validation & Color Lookup
    // ═══════════════════════════════════════════════════════════════════════════

    private boolean validateBlockType(Block block, TargetType type) {
        return switch (type) {
            case SPAWNER              -> block == Blocks.SPAWNER;
            case CHEST                -> block == Blocks.CHEST || block == Blocks.TRAPPED_CHEST || isCopperChestBlock(block);
            case CHEST_MINECART, MISROTATED_CHEST_MINECART, DISPLACED_CHEST_MINECART -> true;
            case CUSTOM_BLOCK         -> filterBlocks.get().contains(block);
            case MISROTATED_DEEPSLATE -> block == Blocks.DEEPSLATE;
            case LOW_Y_STONE_DIRT     -> block == Blocks.STONE || block == Blocks.DIRT;
        };
    }

    private SettingColor getColor(TargetType type) {
        return switch (type) {
            case SPAWNER              -> trackSpawners.get() ? spawnerColor.get() : null;
            case CHEST                -> chestColor.get();
            case CHEST_MINECART       -> chestMinecartColor.get();
            case MISROTATED_CHEST_MINECART -> misrotatedMinecartColor.get();
            case DISPLACED_CHEST_MINECART -> displacedMinecartColor.get();
            case CUSTOM_BLOCK         -> customBlockColor.get();
            case MISROTATED_DEEPSLATE -> misrotatedDeepslateColor.get();
            case LOW_Y_STONE_DIRT     -> lowYStoneDirtColor.get();
        };
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // State Reset Helpers
    // ═══════════════════════════════════════════════════════════════════════════

    private void resetSoftState() {
        wasAutoOpened                  = false;
        silentOpenPending              = false;
        silentFoundWhitelisted         = false;
        pendingBreakCheck              = false;
        silentSlotReadRetryTimer       = 0;
        interactTimeoutTimer           = 0;
        lastOpenedContainer            = null;
        lastOpenedEntity               = null;
        hasPlayedSoundForCurrentScreen = false;
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Utility Helpers
    // ═══════════════════════════════════════════════════════════════════════════

    private void restoreSlot() {
        if (silentMode.get() && previousSlot >= 0 && mc.player != null) {
            mc.player.getInventory().setSelectedSlot(previousSlot);
            previousSlot = -1;
        }
    }

    private int findAxe() {
        for (int i = 0; i < 9; i++)
            if (mc.player.getInventory().getStack(i).isIn(ItemTags.AXES)) return i;
        return -1;
    }

    private int findPickaxe() {
        for (int i = 0; i < 9; i++)
            if (mc.player.getInventory().getStack(i).isIn(ItemTags.PICKAXES)) return i;
        return -1;
    }

    private int findSword() {
        for (int i = 0; i < 9; i++)
            if (mc.player.getInventory().getStack(i).isIn(ItemTags.SWORDS)) return i;
        return -1;
    }

    private int getRandomizedDelay(int baseDelay) {
        if (baseDelay <= 0) return 1;
        return (int) Math.max(1, Math.round(baseDelay * (1.0 + (Math.random() - 0.5) * 0.8)));
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Public API
    // ═══════════════════════════════════════════════════════════════════════════

    public int getTotalTargets() {
        if (mc.player == null || mc.world == null) return 0;

        double rangeSq = Math.pow(range.get() * 16.0, 2);
        int count = 0;
        Set<BlockPos> containers = new HashSet<>();

        for (Map.Entry<BlockPos, TargetType> entry : targets.entrySet()) {
            BlockPos pos = entry.getKey();
            TargetType type = entry.getValue();

            double dx = pos.getX() + 0.5 - mc.player.getX();
            double dz = pos.getZ() + 0.5 - mc.player.getZ();
            if (dx * dx + dz * dz > rangeSq) continue;

            if (!mc.world.getChunkManager().isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) continue;

            if (type != TargetType.CHEST_MINECART && type != TargetType.MISROTATED_CHEST_MINECART && type != TargetType.DISPLACED_CHEST_MINECART) {
                Block currentBlock = mc.world.getBlockState(pos).getBlock();
                if (!validateBlockType(currentBlock, type)) continue;
            }

            if (type == TargetType.CHEST && !containers.add(StorageHighlights.INSTANCE.containerKey(pos))) continue;
            count++;
        }

        return count;
    }

    public int getBrokenChestsCount() { return brokenChestsCount; }
    public int getLootFoundCount()    { return lootFoundCount; }

    public Map<TargetType, Integer> getTargetCounts() {
        Map<TargetType, Integer> counts = new EnumMap<>(TargetType.class);
        for (TargetType type : TargetType.values()) counts.put(type, 0);

        if (mc.player == null || mc.world == null) return counts;

        Set<BlockPos> containers = new HashSet<>();
        double rangeSq = Math.pow(range.get() * 16.0, 2);

        for (Map.Entry<BlockPos, TargetType> entry : targets.entrySet()) {
            BlockPos pos = entry.getKey();
            TargetType type = entry.getValue();

            double dx = pos.getX() + 0.5 - mc.player.getX();
            double dz = pos.getZ() + 0.5 - mc.player.getZ();
            if (dx * dx + dz * dz > rangeSq) continue;

            if (!mc.world.getChunkManager().isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) continue;

            if (type != TargetType.CHEST_MINECART && type != TargetType.MISROTATED_CHEST_MINECART && type != TargetType.DISPLACED_CHEST_MINECART) {
                Block currentBlock = mc.world.getBlockState(pos).getBlock();
                if (!validateBlockType(currentBlock, type)) continue;
            }

            if (type == TargetType.CHEST && !containers.add(StorageHighlights.INSTANCE.containerKey(pos))) continue;
            counts.put(type, counts.get(type) + 1);
        }

        return counts;
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // Internal Data Classes
    // ═══════════════════════════════════════════════════════════════════════════

    private record BeamData(Box box, SettingColor color) {}
}