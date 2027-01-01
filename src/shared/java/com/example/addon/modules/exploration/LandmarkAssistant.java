package com.example.addon.modules.exploration;

import com.example.addon.Tim;
import com.example.addon.modules.movement.RocketPilot;
import com.example.addon.utils.GlowingRegistry;
import com.example.addon.utils.XaeroMinimapWaypoints;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.BlockUpdateEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.misc.Keybind;
import meteordevelopment.orbit.EventHandler;
import net.fabricmc.loader.api.FabricLoader;
import xaero.map.mods.SupportMods;

import java.util.EnumMap;
import java.util.List;

public final class LandmarkAssistant extends Module {
    public enum Kind {
        Chambers("Trial Chambers", "chambers", "chambers-assistant"),
        AncientCity("Ancient City", "city", "city-assistant"),
        Manor("Woodland Mansion", "manor", "manor-assistant"),
        EndCity("End City", "end-city", "gatekeeper");

        public final String label, id, legacy;

        Kind(String label, String id, String legacy) {
            this.label = label;
            this.id = id;
            this.legacy = legacy;
        }

        @Override public String toString() { return label; }
    }

    enum Sound { Tracker, LEVEL_UP, EXPERIENCE_ORB, BELL }
    private final SettingGroup general = settings.getDefaultGroup();
    private final EnumMap<Kind, Setting<Boolean>> enabled = new EnumMap<>(Kind.class);
    final Setting<Kind> editing = general.add(new EnumSetting.Builder<Kind>()
        .name("edit-tracker").description("Choose settings to edit without changing active trackers.")
        .defaultValue(Kind.Chambers).build());
    private final Setting<Keybind> focus = general.add(new KeybindSetting.Builder()
        .name("focus-nearest").description("Hold to highlight only the nearest tracked target.")
        .defaultValue(Keybind.none()).build());
    private final Setting<Boolean> pauseScout = general.add(new BoolSetting.Builder()
        .name("pause-area-scout").description("Pause Rocket Pilot's Area Scout on a new landmark.")
        .defaultValue(false).build());
    private final Setting<Boolean> waypoint = general.add(new BoolSetting.Builder()
        .name("discovery-waypoint").description("Keep one temporary Xaero waypoint at the latest discovery.")
        .defaultValue(false).build());
    private final SettingGroup defaults = settings.createGroup("Shared Defaults");
    final Setting<Integer> range = defaults.add(new IntSetting.Builder()
        .name("range").description("Scan radius in loaded chunks.").defaultValue(16).min(1).max(128).sliderRange(1, 64).build());
    final Setting<LandmarkTracker.RenderMode> render = defaults.add(new EnumSetting.Builder<LandmarkTracker.RenderMode>()
        .name("render-mode").defaultValue(LandmarkTracker.RenderMode.GLOW).build());
    final Setting<Boolean> alerts = defaults.add(new BoolSetting.Builder().name("alerts").defaultValue(true).build());
    final Setting<Sound> sound = defaults.add(new EnumSetting.Builder<Sound>()
        .name("alert-sound").description("Tracker uses the original sound for each tracker.")
        .defaultValue(Sound.Tracker).visible(alerts::get).build());
    final Setting<Double> volume = defaults.add(new DoubleSetting.Builder()
        .name("alert-volume").defaultValue(1).min(0).sliderRange(0, 2).visible(alerts::get).build());
    final Setting<Boolean> disconnect = defaults.add(new BoolSetting.Builder()
        .name("disconnect-on-player").defaultValue(false).build());
    final Setting<Boolean> lowHealth = defaults.add(new BoolSetting.Builder()
        .name("auto-disable-on-low-health").defaultValue(true).build());

    public final ChambersAssistant chambers;
    public final CityAssistant city;
    public final ManorAssistant manor;
    public final EndCityAssistant endCity;
    private final List<LandmarkTracker> trackers;
    private final LandmarkScan scan = new LandmarkScan();
    private final LandmarkFindings findings = new LandmarkFindings();
    private Object world;
    private XaeroMinimapWaypoints.Handle marker;
    private Kind markerOwner;
    private boolean markerWarning;
    private boolean focusing;
    private boolean interaction;
    private Object alertedScreen;
    private boolean checkedPlayers;

    boolean claimInteraction() {
        if (interaction || !LandmarkScan.inGame()) return false;
        interaction = true;
        return true;
    }

    boolean claimLootAlert(Object screen) {
        if (alertedScreen == screen) return false;
        alertedScreen = screen;
        return true;
    }

    boolean checkPlayersOnce() {
        if (checkedPlayers) return false;
        checkedPlayers = true;
        return true;
    }

    public LandmarkAssistant() {
        super(Tim.CATEGORY, "landmark-assistant", "Track structures, hazards and loot with independent controls.", "la");
        for (Kind kind : Kind.values()) {
            enabled.put(kind, general.add(new BoolSetting.Builder().name(switch (kind) {
                case Chambers -> "trial-chambers";
                case AncientCity -> "ancient-cities";
                case Manor -> "woodland-mansions";
                case EndCity -> "end-cities";
            })
                .description("Enable " + kind.label + " tracking.").defaultValue(true).build()));
        }
        chambers = new ChambersAssistant(this);
        city = new CityAssistant(this);
        manor = new ManorAssistant(this);
        endCity = new EndCityAssistant(this);
        trackers = List.of(chambers, city, manor, endCity);
    }

    public static LandmarkAssistant get() {
        return Modules.get().get(LandmarkAssistant.class);
    }

    public void importTracker(Kind kind, boolean active) {
        enabled.get(kind).set(active);
        trackers.get(kind.ordinal()).override.set(true);
    }

    public LandmarkFindings.Summary summary(Kind kind) {
        return findings.summary(kind);
    }

    public boolean tracking(Kind kind) {
        return trackers.get(kind.ordinal()).isActive();
    }

    @Override public void onActivate() {
        if (enabled.values().stream().noneMatch(Setting::get))
            warning("LA: Select at least one tracker in General to start scanning.");
    }

    @Override public void onDeactivate() {
        for (LandmarkTracker tracker : trackers) tracker.setRunning(false);
        findings.clear();
        scan.clear();
        removeMarker();
        markerWarning = focusing = false;
        alertedScreen = null;
        world = null;
    }

    @EventHandler private void onLeave(GameLeftEvent event) { onDeactivate(); }

    @EventHandler private void onTick(TickEvent.Post event) {
        Object current = LandmarkScan.world();
        if (current != world) {
            onDeactivate();
            world = current;
        }
        if (mc.player == null || world == null) return;
        interaction = checkedPlayers = false;
        if (LandmarkScan.inGame()) alertedScreen = null;
        if (!waypoint.get() || (markerOwner != null && !enabled.get(markerOwner).get())) removeMarker();
        focusing = focus.get().isPressed() && LandmarkScan.inGame();
        findings.begin(mc.player.getX(), mc.player.getY(), mc.player.getZ(), pauseScout.get() || waypoint.get());
        scan.clear();
        for (LandmarkTracker tracker : trackers) {
            tracker.setRunning(enabled.get(tracker.kind).get() && LandmarkScan.allowed(tracker.kind));
            if (!tracker.isActive()) continue;
            if (tracker.unsafe()) return;
        }
        if (city.isActive() && city.drinking()) interaction = true;
        for (LandmarkTracker tracker : trackers) {
            if (!tracker.isActive()) continue;
            tracker.onTick(event);
            if (!isActive()) return;
            scan.add(tracker);
        }
        scan.run();
        for (LandmarkTracker tracker : trackers) {
            if (!tracker.isActive()) continue;
            tracker.collect(findings);
            if (focusing) GlowingRegistry.clear(tracker.getClass());
        }
        var discovery = findings.takeDiscovery();
        if (discovery == null) return;
        if (pauseScout.get()) RocketPilot.Discovery.Landmark.report();
        if (waypoint.get()) {
            removeMarker();
            marker = XaeroMinimapWaypoints.addTemporary(discovery.x(), discovery.y(), discovery.z(),
                "LA: " + discovery.kind().label, "LA", "YELLOW");
            if (marker != null) {
                markerOwner = discovery.kind();
                refreshMap();
            }
            if (marker == null && !markerWarning) {
                markerWarning = true;
                warning("LA: Xaero waypoint unavailable.");
            }
        }
    }

    private void removeMarker() {
        if (marker == null) return;
        XaeroMinimapWaypoints.remove(marker);
        marker = null;
        markerOwner = null;
        refreshMap();
    }

    private void refreshMap() {
        if (FabricLoader.getInstance().isModLoaded("xaeroworldmap") && SupportMods.minimap() && SupportMods.xaeroMinimap != null)
            SupportMods.xaeroMinimap.requestWaypointsRefresh();
    }

    @EventHandler private void onRender(Render3DEvent event) {
        if (world == null || world != LandmarkScan.world() || mc.player == null) return;
        if (focusing) {
            LandmarkScan.renderFocus(event, findings.nearest());
            return;
        }
        for (LandmarkTracker tracker : trackers) if (tracker.isActive()) tracker.onRender(event);
    }

    @EventHandler private void onBlockUpdate(BlockUpdateEvent event) {
        scan.invalidate(event.pos);
    }
}
