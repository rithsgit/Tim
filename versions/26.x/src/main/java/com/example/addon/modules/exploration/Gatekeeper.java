package com.example.addon.modules.exploration;

import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.example.addon.Tim;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import com.example.addon.mixin.EndGatewayBlockEntityAccessor;

import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.BlockUpdateEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;

public final class Gatekeeper extends Module {
    public enum RenderMode { GLOW, SPECTRAL, PULSE }
    private net.minecraft.client.multiplayer.ClientLevel world;

    private static final int    CHUNK_SCAN_LIMIT_PER_TICK        = 64;
    private static final int    CLEANUP_INTERVAL_TICKS           = 60;

    public enum BeamStyle  { BOX, GUARDIAN }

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

    // ── State ──────────────────────────────────────────────────────
    private final Map<BlockPos, PortalType>      portals            = new ConcurrentHashMap<>();
    private final Map<BlockPos, PortalStructure> portalStructureMap = new ConcurrentHashMap<>();
    private final Set<ChunkPos>                  scannedChunks      = new HashSet<>();
    private final Set<ChunkPos>                  dirtyChunks        = new HashSet<>();
    private final Set<String>                    notifiedStructures = new HashSet<>();
    private boolean portalsDirty = false;
    private int cleanupTimer = 0;

    // ── Setting Groups ─────────────────────────────────────────────
    private final SettingGroup sgGeneral      = settings.getDefaultGroup();
    private final SettingGroup sgEndDimension = settings.createGroup("End Dimension");
    private final SettingGroup sgRender       = settings.createGroup("Render");
    private final SettingGroup sgBeam         = settings.createGroup("Beam");
    // ── Toggles ────────────────────────────────────────────────────
    private final Setting<Boolean> scanEndPortals = sgEndDimension.add(new BoolSetting.Builder()
        .name("end-portals").description("Scan End portal blocks.").defaultValue(true)
        .onChanged(v -> clearAllState()).build());

    private final Setting<Boolean> scanEndGateways = sgEndDimension.add(new BoolSetting.Builder()
        .name("end-gateways").description("Scan End gateways.").defaultValue(true)
        .onChanged(v -> clearAllState()).build());

    // ── General ────────────────────────────────────────────────────
    private final Setting<Integer> range = sgGeneral.add(new IntSetting.Builder()
        .name("range").description("Detection range in chunks for all features.").defaultValue(16).min(1).max(128).sliderMin(1).sliderMax(64).build());

    // ── End Dimension ──────────────────────────────────────────────
    private final Setting<SettingColor> endPortalColor = sgEndDimension.add(new ColorSetting.Builder()
        .name("end-portal-color").defaultValue(new SettingColor(0, 255, 128, 255)).visible(() -> (scanEndPortals.get())).build());

    private final Setting<SettingColor> endGatewayColor = sgEndDimension.add(new ColorSetting.Builder()
        .name("end-gateway-color").defaultValue(new SettingColor(255, 0, 255, 255)).visible(() -> (scanEndGateways.get())).build());

    // ── Render ─────────────────────────────────────────────────────
    private final Setting<ShapeMode> shapeMode = sgRender.add(new EnumSetting.Builder<ShapeMode>()
        .name("shape-mode").defaultValue(ShapeMode.Both).build());

    private final Setting<RenderMode> renderMode = sgRender.add(new EnumSetting.Builder<RenderMode>()
        .name("render-mode").description("GLOW = layered bloom boxes. SPECTRAL = outline shader. PULSE = fading highlight.").defaultValue(RenderMode.GLOW).build());

    private final Setting<Boolean> dynamicColors = sgRender.add(new BoolSetting.Builder()
        .name("dynamic-colors").defaultValue(false).build());

    private final Setting<Integer> glowLayers = sgRender.add(new IntSetting.Builder()
        .name("glow-layers").description("Number of bloom layers rendered around each target.")
        .defaultValue(4).min(1).sliderMax(8)
        .visible(() -> (renderMode.get() == RenderMode.GLOW || renderMode.get() == RenderMode.PULSE))
        .build()
    );

    private final Setting<Double> glowSpread = sgRender.add(new DoubleSetting.Builder()
        .name("glow-spread").description("How far each bloom layer expands outward (in blocks).")
        .defaultValue(0.04).min(0.01).sliderMax(0.15)
        .visible(() -> (renderMode.get() == RenderMode.GLOW || renderMode.get() == RenderMode.PULSE))
        .build()
    );

    private final Setting<Integer> glowBaseAlpha = sgRender.add(new IntSetting.Builder()
        .name("glow-base-alpha").description("Alpha of the innermost glow layer (0-255).")
        .defaultValue(60).min(10).sliderMax(150)
        .visible(() -> (renderMode.get() == RenderMode.GLOW))
        .build()
    );

    private final Setting<Integer> spectralFillAlpha = sgRender.add(new IntSetting.Builder()
        .name("spectral-fill-alpha")
        .description("Fill alpha for block targets in SPECTRAL mode (0 = invisible, 30 = subtle).")
        .defaultValue(30).min(0).max(120).sliderMax(80)
        .visible(() -> (renderMode.get() == RenderMode.SPECTRAL))
        .build()
    );

    private final Setting<Double> pulseSpeed = sgRender.add(new DoubleSetting.Builder()
        .name("pulse-speed")
        .description("Pulse cycle speed. 1.0 = one full fade in/out per second.")
        .defaultValue(1.0).min(0.1).max(5.0).sliderMax(3.0)
        .visible(() -> (renderMode.get() == RenderMode.PULSE)).build()
    );

    private final Setting<Integer> pulseMinAlpha = sgRender.add(new IntSetting.Builder()
        .name("pulse-min-alpha")
        .description("Lowest alpha reached during the pulse (0 = invisible).")
        .defaultValue(15).min(0).max(255).sliderMax(100)
        .visible(() -> (renderMode.get() == RenderMode.PULSE)).build()
    );

    private final Setting<Integer> pulseMaxAlpha = sgRender.add(new IntSetting.Builder()
        .name("pulse-max-alpha")
        .description("Peak alpha reached during the pulse.")
        .defaultValue(220).min(15).max(255).sliderMax(255)
        .visible(() -> (renderMode.get() == RenderMode.PULSE)).build()
    );

    // ── Beam ───────────────────────────────────────────────────────
    private final Setting<Boolean> showBeam = sgBeam.add(new BoolSetting.Builder()
        .name("show-beam").defaultValue(true).build());

    private final Setting<Integer> beamRange = sgBeam.add(new IntSetting.Builder()
        .name("beam-range")
        .description("Maximum horizontal distance (in chunks) to render the vertical beam.")
        .defaultValue(16)
        .min(1)
        .sliderMax(64)
        .visible(() -> (showBeam.get()))
        .build());

    private final Setting<Boolean> onlyNearestBeam = sgBeam.add(new BoolSetting.Builder()
        .name("nearest-beam")
        .description("Only render the beam for the portal closest to the player.")
        .defaultValue(false)
        .visible(() -> (showBeam.get()))
        .build());

    private final Setting<BeamStyle> beamStyle = sgBeam.add(new EnumSetting.Builder<BeamStyle>()
        .name("beam-style").defaultValue(BeamStyle.GUARDIAN).visible(() -> (showBeam.get())).build());

    private final Setting<Integer> beamWidth = sgBeam.add(new IntSetting.Builder()
        .name("beam-width").description("Width of the box-style beam.").defaultValue(15)
        .visible(() -> (showBeam.get() && beamStyle.get() == BeamStyle.BOX)).build());

    private final Setting<Double> guardianRadius = sgBeam.add(new DoubleSetting.Builder()
        .name("guardian-radius").description("Radius of guardian-style beam strands.").defaultValue(0.08).visible(() -> (showBeam.get() && beamStyle.get() == BeamStyle.GUARDIAN)).build());

    private final Setting<Integer> guardianStrands = sgBeam.add(new IntSetting.Builder()
        .name("guardian-strands").description("Number of rotating strands.").defaultValue(4).visible(() -> (showBeam.get() && beamStyle.get() == BeamStyle.GUARDIAN)).build());

    private final Setting<Double> guardianSpinSpeed = sgBeam.add(new DoubleSetting.Builder()
        .name("guardian-spin-speed").description("Rotation speed of strands.").defaultValue(1.0).visible(() -> (showBeam.get() && beamStyle.get() == BeamStyle.GUARDIAN)).build());

    private final Setting<Integer> guardianCoreAlpha = sgBeam.add(new IntSetting.Builder()
        .name("guardian-core-alpha").description("Alpha of the beam center.").defaultValue(90).visible(() -> (showBeam.get() && beamStyle.get() == BeamStyle.GUARDIAN)).build());

    private final Setting<Integer> guardianStrandAlpha = sgBeam.add(new IntSetting.Builder()
        .name("guardian-strand-alpha").description("Alpha of the rotating strands.").defaultValue(160).visible(() -> (showBeam.get() && beamStyle.get() == BeamStyle.GUARDIAN)).build());

    private final SettingGroup sgAlerts = settings.createGroup("Alerts");
    private final Setting<Boolean> enableAlerts = sgAlerts.add(new BoolSetting.Builder()
        .name("alerts")
        .description("Notify when a new End gateway is detected.")
        .defaultValue(true)

        .build()
    );

    private final Setting<AlertSound> alertSound = sgAlerts.add(new EnumSetting.Builder<AlertSound>()
        .name("alert-sound")
        .description("Which sound to play for module alerts.")
        .defaultValue(AlertSound.ENDER_DRAGON_GROWL)
        .visible(() -> (enableAlerts.get()))
        .build()
    );

    private final Setting<Double> alertVolume = sgAlerts.add(new DoubleSetting.Builder()
        .name("alert-volume")
        .description("Volume of the alert sound. Goes up to 5.0 for extra loud alerts.")
        .defaultValue(1.0).min(0).max(5.0).sliderMax(5.0)
        .visible(() -> (enableAlerts.get()))
        .build()
    );

    public Gatekeeper() {
        super(Tim.CATEGORY, "gatekeeper", "Tracks End portals and End gateways.");
    }

    @Override public void onDeactivate() {
        clearAllState();
        world = null;
    }
    @EventHandler
    private void onLeave(GameLeftEvent event) {
        onDeactivate();
    }

    private void clearAllState() {
        portals.clear(); portalStructureMap.clear(); scannedChunks.clear(); dirtyChunks.clear();
        notifiedStructures.clear(); portalsDirty = false;
    }

    // ── Event Handlers ─────────────────────────────────────────────
    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) return;
        if (world != mc.level) {
            clearAllState();
            world = mc.level;
        }
        if (!scanEndPortals.get() && !scanEndGateways.get()) return;
        if (!dirtyChunks.isEmpty()) { scannedChunks.removeAll(dirtyChunks); dirtyChunks.clear(); }
        BlockPos p = mc.player.blockPosition();
        scanNewChunks(p.getX() >> 4, p.getZ() >> 4);
        if (portalsDirty) { portalsDirty = false; groupPortals(); }

        if (++cleanupTimer >= CLEANUP_INTERVAL_TICKS) {
            cleanupTimer = 0;
            cleanupDistantPortals();
        }
    }

    @EventHandler
    private void onBlockUpdate(BlockUpdateEvent event) {
        if (mc.level == null || world != mc.level) return;
        PortalType type = (event.newState.is(Blocks.END_GATEWAY)) ? PortalType.END_GATEWAY : (event.newState.is(Blocks.END_PORTAL)) ? PortalType.END_PORTAL : null;
        if (type != null && (type == PortalType.END_PORTAL ? scanEndPortals.get() : scanEndGateways.get())) { portals.put(event.pos, type); portalsDirty = true; }
        else if (portals.remove(event.pos) != null) portalsDirty = true;
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (mc.player == null || mc.level == null) return;
        if (world != mc.level) return;
        double beamDistSq = Math.pow(beamRange.get() * 16.0, 2);

        PortalStructure nearest = null;
        if (showBeam.get() && onlyNearestBeam.get()) {
            double minSq = Double.MAX_VALUE;
            for (PortalStructure structure : portalStructureMap.values()) {
                double sq = com.example.addon.utils.MinecraftCompat.position(mc.player).distanceToSqr(structure.boundingBox.getCenter());
                if (sq < minSq) { minSq = sq; nearest = structure; }
            }
        }

        for (PortalStructure structure : portalStructureMap.values()) {
            SettingColor color = getStructureColor(structure);
            if (color == null) continue;
            if (renderMode.get() == RenderMode.SPECTRAL) renderSpectral(event, structure, color);
            else if (renderMode.get() == RenderMode.PULSE) {
                renderPulseBox(event, structure.boundingBox, color);
            } else {
                renderGlowLayers(event, structure.boundingBox, color);
                event.renderer.box(structure.boundingBox, withAlpha(color, 0), color, shapeMode.get(), 0);
            }
            if (showBeam.get() && (nearest == null || structure == nearest) && com.example.addon.utils.MinecraftCompat.position(mc.player).distanceToSqr(structure.boundingBox.getCenter()) <= beamDistSq) {
                SettingColor beamColor = (renderMode.get() == RenderMode.PULSE) ? pulseColor(color) : color;
                renderBeams(event, List.of(new BeamData(structure.boundingBox, beamColor)));
            }
        }
    }

    // ── Gatekeeper Core Logic ──────────────────────────────────────
    private void scanNewChunks(int centerChunkX, int centerChunkZ) {
        int r = range.get(), rSq = r * r, scanned = 0;
        for (int d = 0; d <= r; d++) {
            for (int x = -d; x <= d; x++) {
                if (tryScanChunk(centerChunkX + x, centerChunkZ - d, rSq, centerChunkX, centerChunkZ)) {
                    if (++scanned >= CHUNK_SCAN_LIMIT_PER_TICK) return;
                }
                if (d > 0 && tryScanChunk(centerChunkX + x, centerChunkZ + d, rSq, centerChunkX, centerChunkZ)) {
                    if (++scanned >= CHUNK_SCAN_LIMIT_PER_TICK) return;
                }
            }
            for (int z = -d + 1; z < d; z++) {
                if (tryScanChunk(centerChunkX - d, centerChunkZ + z, rSq, centerChunkX, centerChunkZ)) {
                    if (++scanned >= CHUNK_SCAN_LIMIT_PER_TICK) return;
                }
                if (tryScanChunk(centerChunkX + d, centerChunkZ + z, rSq, centerChunkX, centerChunkZ)) {
                    if (++scanned >= CHUNK_SCAN_LIMIT_PER_TICK) return;
                }
            }
        }
    }

    private boolean tryScanChunk(int cx, int cz, int rSq, int centerCX, int centerCZ) {
        int dx = cx - centerCX, dz = cz - centerCZ;
        if (dx * dx + dz * dz > rSq) return false;

        ChunkPos cp = new ChunkPos(cx, cz);
        if (scannedChunks.contains(cp)) return false;

        LevelChunk chunk = mc.level.getChunkSource().getChunkNow(cx, cz);
        if (chunk != null) {
            scanChunk(chunk);
            scannedChunks.add(cp);
            return true;
        }
        return false;
    }

    private void scanChunk(LevelChunk chunk) {
        LevelChunkSection[] sections = chunk.getSections();
        int chunkX = chunk.getPos().x() << 4;
        int chunkZ = chunk.getPos().z() << 4;

        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (section == null || section.hasOnlyAir()) continue;

            // High-performance check: Skip entire section if no target blocks exist in the palette
            boolean hasPortal = scanEndPortals.get() && section.maybeHas(state -> state.is(Blocks.END_PORTAL));
            boolean hasGateway = scanEndGateways.get() && section.maybeHas(state -> state.is(Blocks.END_GATEWAY));
            if (!hasPortal && !hasGateway) continue;

            int sectionMinY = (chunk.getMinSectionY() + i) * 16;
            for (int x = 0; x < 16; x++) {
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        var state = section.getBlockState(x, y, z);
                        if (hasPortal && state.is(Blocks.END_PORTAL)) {
                            BlockPos pos = new BlockPos(chunkX + x, sectionMinY + y, chunkZ + z);
                            if (!portals.containsKey(pos)) {
                                portals.put(pos, PortalType.END_PORTAL);
                                portalsDirty = true;
                            }
                        } else if (hasGateway && state.is(Blocks.END_GATEWAY)) {
                            BlockPos pos = new BlockPos(chunkX + x, sectionMinY + y, chunkZ + z);
                            if (!portals.containsKey(pos)) {
                                portals.put(pos, PortalType.END_GATEWAY);
                                portalsDirty = true;
                            }
                        }
                    }
                }
            }
        }
    }

    private void groupPortals() {
        Set<BlockPos> visited = new HashSet<>();
        Set<BlockPos> active = new HashSet<>();

        for (BlockPos startPos : portals.keySet()) {
            if (visited.contains(startPos)) continue;
            PortalType type = portals.get(startPos);
            Set<BlockPos> component = new HashSet<>();
            Queue<BlockPos> queue = new LinkedList<>();
            AABB structureBox = new AABB(startPos);
            queue.add(startPos); visited.add(startPos);
            while (!queue.isEmpty()) {
                BlockPos current = queue.poll();
                component.add(current);
                for (Direction dir : Direction.values()) {
                    BlockPos neighbor = current.relative(dir);
                    if (portals.get(neighbor) == type && visited.add(neighbor)) {
                        queue.add(neighbor); structureBox = structureBox.minmax(new AABB(neighbor));
                    }
                }
            }
            BlockPos anchor = componentAnchor(component);
            active.add(anchor);
            BlockPos dest = null;
            if (type == PortalType.END_GATEWAY) {
                BlockEntity be = mc.level.getBlockEntity(anchor);
                if (be instanceof TheEndGatewayBlockEntity gateway) {
                    dest = ((EndGatewayBlockEntityAccessor) gateway).getExitPortalPos();
                }
            }
            portalStructureMap.put(anchor, new PortalStructure(structureBox.inflate(0.02), component, type, dest));
            if (type == PortalType.END_GATEWAY) notifyGateway(anchor, dest);
        }
        portalStructureMap.keySet().retainAll(active);
    }

    private void cleanupDistantPortals() {
        if (mc.player == null) return;
        double distSq = Math.pow(range.get() * 16 + 64, 2);
        if (portals.entrySet().removeIf(e -> e.getKey().distToCenterSqr(com.example.addon.utils.MinecraftCompat.position(mc.player)) > distSq)) portalsDirty = true;

        int px = mc.player.blockPosition().getX() >> 4, pz = mc.player.blockPosition().getZ() >> 4;
        int rSq = range.get() * range.get();
        scannedChunks.removeIf(cp -> (cp.x() - px) * (cp.x() - px) + (cp.z() - pz) * (cp.z() - pz) > rSq);
    }

    private void notifyGateway(BlockPos pos, BlockPos dest) {
        String id = "GW_" + pos.toShortString();
        if (!enableAlerts.get() || !notifiedStructures.add(id)) return;
        info("§dEnd Gateway §7detected");
        playAlert();
    }

    private BlockPos componentAnchor(Set<BlockPos> comp) {
        BlockPos anchor = null;
        for (BlockPos p : comp) if (anchor == null || p.getY() < anchor.getY() || (p.getY() == anchor.getY() && p.getX() < anchor.getX())) anchor = p;
        return anchor;
    }

    // ── Unified Render Helpers ─────────────────────────────────────
    private void renderSpectral(Render3DEvent event, PortalStructure structure, SettingColor color) {
        event.renderer.box(structure.boundingBox.inflate(0.05), withAlpha(color, spectralFillAlpha.get()), withAlpha(color, 255), ShapeMode.Both, 0);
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

    private SettingColor pulseColor(SettingColor base) {
        return withAlpha(base, applyPulse(base.a));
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

    private void renderBeams(Render3DEvent event, List<BeamData> beams) {
        for (BeamData beam : beams) {
            if (beamStyle.get() == BeamStyle.GUARDIAN) renderGuardianBeam(event, beam.box, beam.color);
            else renderBoxBeam(event, beam.box, beam.color);
        }
    }

    private void renderBoxBeam(Render3DEvent event, AABB anchorBox, SettingColor color) {
        double beamSize = beamWidth.get() / 100.0, centerX = (anchorBox.minX + anchorBox.maxX) / 2.0, centerZ = (anchorBox.minZ + anchorBox.maxZ) / 2.0;
        int worldBot = mc.level.getMinY(), worldTop = worldBot + mc.level.getHeight();
        AABB beamBox = new AABB(centerX - beamSize, worldBot, centerZ - beamSize, centerX + beamSize, worldTop, centerZ + beamSize);
        renderGlowLayers(event, beamBox, color);
        event.renderer.box(beamBox, withAlpha(color, 60), color, ShapeMode.Both, 0);
    }

    private void renderGuardianBeam(Render3DEvent event, AABB anchorBox, SettingColor color) {
        double cx = (anchorBox.minX + anchorBox.maxX) / 2.0, cz = (anchorBox.minZ + anchorBox.maxZ) / 2.0;
        int worldBot = mc.level.getMinY(), worldTop = worldBot + mc.level.getHeight();
        double radius = guardianRadius.get(), rotationRad = (System.currentTimeMillis() % 6000L) / 6000.0 * Math.PI * 2.0;
        for (int i = 0; i < guardianStrands.get(); i++) {
            double angle = rotationRad + (Math.PI * 2.0 / guardianStrands.get()) * i;
            AABB strandBox = new AABB(cx + Math.cos(angle) * radius - 0.01, worldBot, cz + Math.sin(angle) * radius - 0.01, cx + Math.cos(angle) * radius + 0.01, worldTop, cz + Math.sin(angle) * radius + 0.01);
            event.renderer.box(strandBox, withAlpha(color, guardianStrandAlpha.get() / 2), withAlpha(color, guardianStrandAlpha.get()), ShapeMode.Both, 0);
        }
    }

    // ── Utility Helpers ────────────────────────────────────────────
    private SettingColor getStructureColor(PortalStructure structure) {
        if (dynamicColors.get()) {
            float hue = ( (structure.type == PortalType.END_PORTAL ? 0.333f : 0.667f) + (System.currentTimeMillis() % 3000) / 3000f) % 1f;
            int rgb = java.awt.Color.HSBtoRGB(hue, 0.8f, 1.0f);
            return new SettingColor((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, 255);
        }
        return structure.type == PortalType.END_PORTAL ? endPortalColor.get() : endGatewayColor.get();
    }

    private SettingColor withAlpha(SettingColor color, int alpha) {
        return new SettingColor(color.r, color.g, color.b, Math.min(255, Math.max(0, alpha)));
    }

    private void playAlert() {
        if (mc.player == null) return;
        if (!enableAlerts.get()) return;
        SoundEvent sound = switch (alertSound.get()) {
            case LEVEL_UP -> SoundEvents.PLAYER_LEVELUP;
            case SHULKER_TELEPORT -> SoundEvents.SHULKER_TELEPORT;
            case EXPERIENCE_ORB -> SoundEvents.EXPERIENCE_ORB_PICKUP;
            case BELL -> SoundEvents.BELL_BLOCK;
            case ENDER_DRAGON_GROWL -> SoundEvents.ENDER_DRAGON_GROWL;
        };
        mc.player.playSound(sound, alertVolume.get().floatValue(), 1.0f);
    }

    // ── Public API ─────────────────────────────────────────────────
    public void markChunkDirty(ChunkPos cp) { scannedChunks.remove(cp); dirtyChunks.add(cp); portalsDirty = true; }

    public int getTotalEndPortals() { return (int) portalStructureMap.values().stream().filter(s -> s.type == PortalType.END_PORTAL).count(); }
    public int getTotalGateways()   { return (int) portalStructureMap.values().stream().filter(s -> s.type == PortalType.END_GATEWAY).count(); }

    // ── Inner Types ────────────────────────────────────────────────
    private enum PortalType { END_PORTAL, END_GATEWAY }

    private static class PortalStructure {
        final AABB boundingBox;
        final Set<BlockPos> portalBlocks;
        final PortalType type;
        final BlockPos destination;

        PortalStructure(AABB bb, Set<BlockPos> pb, PortalType t, BlockPos dest) {
            this.boundingBox = bb; this.portalBlocks = pb; this.type = t; this.destination = dest;
        }
    }

    private record BeamData(AABB box, SettingColor color) {}
}
