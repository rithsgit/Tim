package com.example.addon.utils.exploration;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import com.example.addon.utils.exploration.DungeonActivity.Kind;
import com.example.addon.utils.exploration.DungeonActivity.Access;
import com.example.addon.utils.exploration.DungeonActivity.Sensitivity;
import com.example.addon.utils.exploration.DungeonActivity.Evidence;
import com.example.addon.utils.exploration.DungeonProximity.Mode;
import com.example.addon.utils.exploration.DungeonProximity.Search;
import com.example.addon.utils.exploration.DungeonActivity.Point;
import com.example.addon.utils.exploration.DungeonActivity.Room;
import com.example.addon.utils.exploration.DungeonActivity.Span;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;

public final class DungeonActivityTracker<C> {
    public enum EvidenceMode { EntranceOnly, FullPath, Both }

    private final Setting<EvidenceMode> evidenceMode;
    private final Setting<Integer> evidenceOpacity;
    private final Setting<Boolean> evidenceBeams;
    private final Setting<Boolean> highlightSplits;
    private final Setting<Integer> maxSplitGap;
    private final DungeonSplitShafts splits = new DungeonSplitShafts();
    private final Setting<Boolean> enabled, activityBeams, segmented, highlight, ignoreOwnEdits, debug;
    private final Setting<Integer> threshold, shaftDepth, shaftRadius, tunnelLength;
    private final Setting<Boolean> forgiving, water, unqualified, nearbyHighlights;
    private final Setting<Mode> routeMode;
    private final Setting<Integer> horizontal, vertical;
    private final Map<Kind, Setting<Boolean>> detectors = new EnumMap<>(Kind.class);
    private final Map<Kind, Setting<SettingColor>> colors = new EnumMap<>(Kind.class);
    private final Map<Kind, SettingColor> fixedColors = new EnumMap<>(Kind.class);
    private final DungeonActivityScan<C> results = new DungeonActivityScan<>();
    private boolean tunnelersMode;

    public DungeonActivityTracker(SettingGroup group, BooleanSupplier nearbyTorches, Runnable resetTargets) {
        enabled = group.add(new BoolSetting.Builder().name("activity-detection")
            .description("Find qualifying Overworld dungeon chests even when separate chest highlights are off.")
            .defaultValue(false).onChanged(v -> { clear(); resetTargets.run(); }).build());
        threshold = group.add(new IntSetting.Builder().name("minimum-activity-score")
            .description("Only display rooms with at least this many points across enabled clues.")
            .defaultValue(50).min(1).max(DungeonActivity.MAX_SCORE).sliderRange(1, DungeonActivity.MAX_SCORE).visible(enabled::get).build());
        group.add(new EnumSetting.Builder<Sensitivity>().name("detection-sensitivity")
            .description("Apply a preset to depth, radius, tunnel length, irregularities and water. Adjust them below.")
            .defaultValue(Sensitivity.Balanced).onChanged(this::applyPreset).visible(enabled::get).build());
        Access defaults = Sensitivity.Balanced.settings;
        routeMode = group.add(new EnumSetting.Builder<Mode>().name("access-detection-mode")
            .description("Connected uses dungeon entrances, Proximity uses disconnected routes at half points, Both favours connected routes.")
            .defaultValue(Mode.Both).visible(enabled::get).build());
        horizontal = group.add(new IntSetting.Builder().name("proximity-horizontal-radius")
            .description("Horizontal distance in blocks from the dungeon footprint to nearby routes.")
            .defaultValue(12).min(0).max(32).sliderRange(0, 32).visible(this::showProximity).build());
        vertical = group.add(new IntSetting.Builder().name("proximity-vertical-radius")
            .description("Blocks above or below the room to search for nearby routes.")
            .defaultValue(16).min(0).max(32).sliderRange(0, 32).visible(this::showProximity).build());
        shaftDepth = group.add(new IntSetting.Builder().name("minimum-shaft-depth")
            .description("Minimum vertical shaft length. Depths 3-5 score 15 points, 6+ score 35.")
            .defaultValue(DungeonActivity.MIN_SHAFT_DEPTH).min(DungeonActivity.MIN_SHAFT_DEPTH).max(32).sliderRange(3, 16)
            .visible(this::showShaftSettings).build());
        shaftRadius = group.add(new IntSetting.Builder().name("shaft-search-radius")
            .description("Blocks to follow a straight passage beyond a dungeon wall. Zero checks only roof and floor.")
            .defaultValue(defaults.radius()).min(0).max(16).sliderRange(0, 16)
            .visible(() -> showShaftSettings() && routeMode.get() != Mode.Proximity).build());
        tunnelLength = group.add(new IntSetting.Builder().name("minimum-tunnel-length")
            .description("Minimum connected blocks including the wall opening.")
            .defaultValue(defaults.length()).min(3).max(32).sliderRange(3, 16)
            .visible(() -> enabled.get() && detectors.get(Kind.TUNNEL).get()).build());
        forgiving = group.add(new BoolSetting.Builder().name("allow-irregularities")
            .description("Allow small gaps, obstructions and staggered shafts.")
            .defaultValue(defaults.forgiving()).visible(enabled::get).build());
        water = group.add(new BoolSetting.Builder().name("water-shafts")
            .description("Count enclosed water columns as open shafts.")
            .defaultValue(defaults.water()).visible(this::showShaftSettings).build());
        ignoreOwnEdits = group.add(new BoolSetting.Builder().name("ignore-own-edits")
            .description("Exclude your own changes from scoring. Disable to test holes you dug. Locally placed chests remain protected.")
            .defaultValue(true).visible(enabled::get).build());
        debug = group.add(new BoolSetting.Builder().name("activity-debug-hud")
            .description("Show the nearest dungeon with a chest and its enabled clues before applying the score threshold.")
            .defaultValue(false).visible(enabled::get).build());
        activityBeams = group.add(new BoolSetting.Builder().name("activity-beams")
            .description("Show evidence-coloured beams on qualifying chests. Turn off to use Chest Beam Mode instead.")
            .defaultValue(true).visible(enabled::get).build());
        segmented = group.add(new BoolSetting.Builder().name("segmented-activity-beams")
            .description("Show a segment for each clue instead of only the highest scoring colour.")
            .defaultValue(true).visible(this::beams).build());
        highlight = group.add(new BoolSetting.Builder().name("highlight-evidence")
            .description("Highlight qualifying activity clues in their individual colours.")
            .defaultValue(true).visible(enabled::get).build());
        unqualified = group.add(new BoolSetting.Builder().name("highlight-unqualified-evidence")
            .description("Draw access routes below the score threshold without beams, alerts or loot automation.")
            .defaultValue(false).visible(() -> enabled.get() && highlight.get()).build());
        nearbyHighlights = group.add(new BoolSetting.Builder().name("highlight-nearby-routes")
            .description("Preview disconnected routes even below the score threshold. Does not enable beams, alerts or automation.")
            .defaultValue(true).visible(() -> showProximity() && highlight.get() && !unqualified.get()).build());
        evidenceMode = group.add(new EnumSetting.Builder<EvidenceMode>().name("evidence-render-mode")
            .description("Mark the entrance, outline the detected route, or show both. Other clues remain single blocks.")
            .defaultValue(EvidenceMode.EntranceOnly).visible(() -> enabled.get() && highlight.get()).build());
        highlightSplits = group.add(new BoolSetting.Builder().name("highlight-split-shafts")
            .description("Outline aligned shaft sections and mark cave gaps with rings and dashes. Visual only.")
            .defaultValue(true).visible(this::showSplitSettings).build());
        maxSplitGap = group.add(new IntSetting.Builder().name("maximum-split-gap")
            .description("Maximum open blocks between two enclosed sections of a vertical shaft.")
            .defaultValue(16).min(1).max(64).sliderRange(1, 64)
            .visible(() -> showSplitSettings() && highlightSplits.get()).build());
        evidenceOpacity = group.add(new IntSetting.Builder().name("evidence-opacity")
            .description("Scales the current render mode's fill and glow. Zero keeps outlines only; 255 uses full strength. Does not affect beams.")
            .defaultValue(45).min(0).max(255).sliderRange(0, 255).visible(() -> enabled.get() && highlight.get()).build());
        evidenceBeams = group.add(new BoolSetting.Builder().name("evidence-beams")
            .description("Draw separate beams above qualifying open and filled shafts, independent of chest beams.")
            .defaultValue(false).visible(this::showShaftSettings).build());
        for (Kind kind : Kind.values()) {
            if (kind == Kind.UTILITY || kind == Kind.ENDER_CHEST) {
                fixedColors.put(kind, new SettingColor(kind.rgb >> 16, kind.rgb >> 8 & 255, kind.rgb & 255, 255));
                continue;
            }
            Setting<Boolean> detector = group.add(new BoolSetting.Builder().name("detect-" + kind.id)
                .description(switch (kind) {
                    case ACTIVE -> "Add 25 points once for living mobs within five blocks of an intact spawner.";
                    case ROOM_LIGHT -> "Add 50 points for a lit player-made light source inside the dungeon.";
                    case DUG -> "Count the strongest connected open shaft (15 or 35 points).";
                    case FILLED -> "Count the strongest capped, partially or fully filled shaft (15 or 35 points).";
                    case TUNNEL -> "Count an enclosed tunnel or staircase once per room (25 points).";
                    default -> "Count this clue once per room (" + kind.points + " points).";
                })
                .defaultValue(true).visible(enabled::get).build());
            detectors.put(kind, detector);
            colors.put(kind, group.add(new ColorSetting.Builder().name(kind.id + "-beam-color")
                .description(kind == Kind.ROOM_LIGHT ? "Shared by nearby torch highlights and room-light evidence." : "Activity beam and evidence colour.")
                .defaultValue(new SettingColor(kind.rgb >> 16, kind.rgb >> 8 & 255, kind.rgb & 255, 255))
                .visible(() -> enabled.get() && detector.get() && (beams() || highlight.get()
                    || evidenceBeams.get() && (kind == Kind.DUG || kind == Kind.FILLED))
                    || kind == Kind.ROOM_LIGHT && nearbyTorches.getAsBoolean()).build()));
        }
    }

    private void applyPreset(Sensitivity preset) {
        Access settings = preset.settings;
        shaftDepth.set(settings.depth());
        shaftRadius.set(settings.radius());
        tunnelLength.set(settings.length());
        forgiving.set(settings.forgiving());
        water.set(settings.water());
    }

    private boolean showProximity() { return enabled.get() && routeMode.get() != Mode.Connected; }

    private boolean showShaftSettings() {
        return enabled.get() && (detectors.get(Kind.DUG).get() || detectors.get(Kind.FILLED).get());
    }

    private boolean showSplitSettings() {
        return enabled.get() && highlight.get() && detectors.get(Kind.DUG).get();
    }

    public boolean ignoreOwnEdits() { return ignoreOwnEdits.get(); }
    public void clear() { results.clear(); splits.clear(); tunnelersMode = false; }
    public boolean enabled() { return enabled.get(); }
    public boolean beams() { return enabled.get() && activityBeams.get(); }
    public void useMaximumScore() { threshold.set(DungeonActivity.MAX_SCORE); }
    public boolean segmented() { return segmented.get(); }
    public boolean highlight() { return highlight.get(); }
    public boolean showPath() { return evidenceMode.get() != EvidenceMode.EntranceOnly; }
    public boolean showEntrance() { return evidenceMode.get() != EvidenceMode.FullPath; }
    public int evidenceOpacity() { return evidenceOpacity.get(); }
    public boolean evidenceBeams() { return evidenceBeams.get(); }
    public SettingColor color(Kind kind) {
        Setting<SettingColor> color = colors.get(kind);
        return color != null ? color.get() : fixedColors.get(kind);
    }
    public Setting<SettingColor> torchColorSetting() { return colors.get(Kind.ROOM_LIGHT); }
    public Setting<Boolean> roomLightSetting() { return detectors.get(Kind.ROOM_LIGHT); }
    public List<Room> rooms(Object current) { return results.rooms(current); }
    public List<Evidence> previews(Object current) {
        if (!highlight.get()) return List.of();
        if (tunnelersMode || unqualified.get()) return results.previews(current);
        return nearbyHighlights.get() && showProximity() ? results.nearbyPreviews(current) : List.of();
    }
    public String summary(Object current, boolean hideEmpty) {
        return results.summary(current, hideEmpty, debug.get());
    }
    public void discover(Object current, C chunk) { results.discover(current, chunk); }

    public void tick(Object current, Set<C> scanned, Predicate<C> loaded, Function<C, List<Room>> scan,
                     DungeonActivity.Grid grid, DungeonActivity.Grid routeGrid, Predicate<Point> inRange, Predicate<Point> activeSpawner,
                     Function<Point, ?> containerKey, int x, int y, int z, DungeonTunnelers.Detections tunnelers) {
        tunnelersMode = tunnelers != null;
        results.tick(current, scanned, loaded, scan, grid, inRange, activeSpawner, containerKey, x, y, z,
            threshold.get(), kind -> !detectors.containsKey(kind) || detectors.get(kind).get(),
            new Access(shaftDepth.get(), shaftRadius.get(), tunnelLength.get(), forgiving.get(), water.get()),
            new Search(routeMode.get(), horizontal.get(), vertical.get()), debug.get(), tunnelers, routeGrid);
        splits.clear();
        if (!highlightSplits.get() || !showSplitSettings()) return;
        int gap = maxSplitGap.get(), depth = shaftDepth.get();
        for (Room room : rooms(current)) {
            for (Evidence route : room.routes()) splits.trace(route, routeGrid, gap, depth, water.get());
        }
        for (Evidence route : previews(current)) splits.trace(route, routeGrid, gap, depth, water.get());
    }

    public void renderSplitShafts(Object current, Render3DEvent event) {
        if (splits.gaps.isEmpty() || !highlightSplits.get() || !showSplitSettings()
            || (rooms(current).isEmpty() && previews(current).isEmpty())) return;
        SettingColor color = color(Kind.DUG);
        for (Span section : splits.sections) {
            event.renderer.boxLines(section.minX(), section.minY(), section.minZ(),
                section.maxX() + 1, section.maxY() + 1, section.maxZ() + 1, color, 0);
        }
        for (Span gap : splits.gaps) {
            double x = gap.minX() + 0.5, z = gap.minZ() + 0.5;
            for (int y = gap.minY(); y <= gap.maxY(); y++) {
                event.renderer.line(x, y + 0.2, z, x, y + 0.8, z, color);
            }
            drawRing(event, x, gap.minY(), z, color);
            drawRing(event, x, gap.maxY() + 1, z, color);
        }
    }

    private static void drawRing(Render3DEvent event, double x, double y, double z, SettingColor color) {
        double previousX = x + 0.4, previousZ = z;
        for (int i = 1; i <= 16; i++) {
            double angle = i * Math.PI / 8;
            double nextX = x + 0.4 * Math.cos(angle), nextZ = z + 0.4 * Math.sin(angle);
            event.renderer.line(previousX, y, previousZ, nextX, y, nextZ, color);
            previousX = nextX;
            previousZ = nextZ;
        }
    }
}

final class DungeonActivityScan<C> {
    private final LinkedHashSet<C> discovered = new LinkedHashSet<>();
    private final ArrayDeque<C> pending = new ArrayDeque<>();
    private final Map<C, List<Room>> cache = new HashMap<>();
    private final List<Room> visible = new ArrayList<>();
    private final List<Evidence> previews = new ArrayList<>();
    private final List<Evidence> nearbyPreviews = new ArrayList<>();
    private final Map<Point, DungeonProximity> proximity = new HashMap<>();
    private Object world;
    private int refresh;
    private String summary;
    private String diagnostic;
    private String status;

    public void clear() {
        world = null;
        refresh = 0;
        discovered.clear();
        pending.clear();
        cache.clear();
        proximity.clear();
        visible.clear();
        previews.clear();
        nearbyPreviews.clear();
        summary = null;
        diagnostic = null;
        status = null;
    }

    public List<Room> rooms(Object current) { return world == current ? visible : List.of(); }
    public List<Evidence> previews(Object current) { return world == current ? previews : List.of(); }
    public List<Evidence> nearbyPreviews(Object current) { return world == current ? nearbyPreviews : List.of(); }
    public String summary(Object current, boolean hideEmpty, boolean debug) {
        if (world != current) return null;
        if (debug && diagnostic != null) return diagnostic;
        return summary != null || hideEmpty ? summary : status;
    }

    private void useWorld(Object current) {
        if (world != current) {
            clear();
            world = current;
        }
    }

    public void discover(Object current, C chunk) {
        useWorld(current);
        discovered.add(chunk);
    }

    public <K> void tick(Object current, Set<C> scanned, Predicate<C> loaded, Function<C, List<Room>> scan,
                     DungeonActivity.Grid grid, Predicate<Point> inRange, Predicate<Point> activeSpawner,
                     Function<Point, K> containerKey, int x, int y, int z, int threshold, Predicate<Kind> enabled,
                     Access access, Search search, boolean debug) {
        tick(current, scanned, loaded, scan, grid, inRange, activeSpawner, containerKey, x, y, z, threshold,
            enabled, access, search, debug, null, grid);
    }

    public <K> void tick(Object current, Set<C> scanned, Predicate<C> loaded, Function<C, List<Room>> scan,
                     DungeonActivity.Grid grid, Predicate<Point> inRange, Predicate<Point> activeSpawner,
                     Function<Point, K> containerKey, int x, int y, int z, int threshold, Predicate<Kind> enabled,
                     Access access, Search search, boolean debug, DungeonTunnelers.Detections tunnelers) {
        tick(current, scanned, loaded, scan, grid, inRange, activeSpawner, containerKey, x, y, z, threshold,
            enabled, access, search, debug, tunnelers, grid);
    }

    public <K> void tick(Object current, Set<C> scanned, Predicate<C> loaded, Function<C, List<Room>> scan,
                     DungeonActivity.Grid grid, Predicate<Point> inRange, Predicate<Point> activeSpawner,
                     Function<Point, K> containerKey, int x, int y, int z, int threshold, Predicate<Kind> enabled,
                     Access access, Search search, boolean debug, DungeonTunnelers.Detections tunnelers, DungeonActivity.Grid routeGrid) {
        useWorld(current);
        if (pending.isEmpty() && refresh <= 0) {
            for (C chunk : scanned) if (!discovered.contains(chunk)) pending.add(chunk);
            refresh = 20;
        }
        refresh--;
        // Match discovery throughput; reserve one refresh slot during sustained movement.
        int budget = discovered.isEmpty() ? 4 : 10;
        for (int i = 0; i < budget && (!discovered.isEmpty() || !pending.isEmpty()); i++) {
            C chunk = !discovered.isEmpty() && (i < budget - 1 || pending.isEmpty())
                ? discovered.removeFirst() : pending.removeFirst();
            if (!scanned.contains(chunk) || !loaded.test(chunk)) continue;
            List<Room> rooms = scan.apply(chunk);
            if (rooms.isEmpty()) cache.remove(chunk);
            else cache.put(chunk, rooms);
        }
        cache.keySet().removeIf(c -> !scanned.contains(c) || !loaded.test(c));
        visible.clear();
        previews.clear();
        nearbyPreviews.clear();
        Set<Point> searching = new HashSet<>();
        Room nearest = null;
        Set<K> containers = new HashSet<>();
        boolean belowThreshold = false;
        boolean waiting = scanned.isEmpty();
        double distance = Double.MAX_VALUE;
        double debugDistance = Double.MAX_VALUE;
        Room candidate = null;
        String disabledShafts = "";
        for (List<Room> rooms : cache.values()) {
            for (Room cached : rooms) {
                // Cache discovery, not permission to interact with a changed room.
                Room room = cached.refresh(grid, access);
                if (room == null) {
                    Point center = cached.center();
                    if (grid.at(center.x(), center.y(), center.z()) == DungeonActivity.Cell.UNKNOWN) waiting = true;
                    continue;
                }
                if (room.chests().stream().noneMatch(inRange)) continue;
                List<Evidence> localRoutes = List.of();
                if (tunnelers != null) {
                    Room supplemental = room.refresh(routeGrid, access);
                    if (search.mode() != Mode.Connected) {
                        searching.add(room.corner());
                        supplemental = proximity.computeIfAbsent(room.corner(), key -> new DungeonProximity())
                            .update(supplemental, routeGrid, access, search);
                    }
                    room = DungeonTunnelers.supplement(
                        DungeonTunnelers.apply(room, routeGrid, tunnelers, search, access.water()), supplemental);
                    localRoutes = supplemental.routes();
                } else if (search.mode() != Mode.Connected) {
                    searching.add(room.corner());
                    room = proximity.computeIfAbsent(room.corner(), key -> new DungeonProximity())
                        .update(room, grid, access, search);
                }
                Room filtered = room.loot(0, enabled, inRange, activeSpawner);
                if (filtered == null) continue;
                boolean qualifies = filtered.score() >= threshold;
                if (qualifies) visible.add(filtered);
                else {
                    previews.addAll(filtered.routes());
                    for (Evidence e : filtered.routes()) if (e.nearby()) nearbyPreviews.add(e);
                    belowThreshold = true;
                }
                // Keep scored routes first. Local-only previews never qualify a room for loot.
                for (Evidence route : localRoutes) {
                    if (!enabled.test(route.kind()) || DungeonProximity.overlaps(route, room.routes())) continue;
                    previews.add(route);
                    if (route.nearby()) nearbyPreviews.add(route);
                }
                if (!qualifies && !debug) continue;
                for (Point p : filtered.chests()) {
                    int dx = p.x() - x, dy = p.y() - y, dz = p.z() - z;
                    double squared = dx * dx + dy * dy + dz * dz;
                    if (debug && squared < debugDistance) {
                        candidate = filtered;
                        debugDistance = squared;
                        disabledShafts = room.routes().stream()
                            .filter(e -> e.shaft() != null && !enabled.test(e.kind()))
                            .map(e -> " | " + e.label() + " disabled").distinct().collect(Collectors.joining());
                    }
                    if (!qualifies) continue;
                    containers.add(containerKey.apply(p));
                    if (squared < distance) {
                        distance = squared;
                        nearest = filtered;
                    }
                }
            }
        }
        proximity.keySet().retainAll(searching);
        status = belowThreshold ? "Below " + threshold + " pts" : waiting ? "Waiting for terrain" : "Searching";
        diagnostic = !debug ? null : candidate == null ? "Debug: " + status
            : "Debug: " + Math.round(Math.sqrt(debugDistance)) + "m | " + candidate.score() + "/" + threshold
                + " pts | " + (candidate.evidence().isEmpty() ? "No enabled clues" : candidate.evidence().stream()
                    .map(e -> e.label() + " +" + e.points()).collect(Collectors.joining(", ")))
                + " | Chest confirmed" + disabledShafts + candidate.diagnostics();
        int count = containers.size();
        summary = nearest == null ? null : count + (count == 1 ? " chest | " : " chests | ") + Math.round(Math.sqrt(distance)) + "m | "
            + nearest.score() + " pts | " + nearest.evidence().stream()
            .map(Evidence::label).collect(Collectors.joining(", "));
    }
}
