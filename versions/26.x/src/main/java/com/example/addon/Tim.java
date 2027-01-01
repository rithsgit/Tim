package com.example.addon;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.example.addon.hud.BaromineHud;
import com.example.addon.hud.ChambersAssistantHud;
import com.example.addon.hud.CityAssistantHud;
import com.example.addon.hud.DetonovaHud;
import com.example.addon.hud.DungeonAssistantHud;
import com.example.addon.hud.DuraPanelHUD;
import com.example.addon.hud.EightToOneHUD;
import com.example.addon.hud.EndAssistantHud;
import com.example.addon.hud.GatekeeperHUD;
import com.example.addon.hud.InfoAssistantHud;
import com.example.addon.hud.LastSeenPlayerHud;
import com.example.addon.hud.LootLensHud;
import com.example.addon.hud.MotanceHud;
import com.example.addon.hud.NeighbourhoodWatchHUD;
import com.example.addon.hud.PortalStockHud;
import com.example.addon.hud.PositionHud;
import com.example.addon.hud.RocketPilotHud;
import com.example.addon.hud.SecondLifeHUD;
import com.example.addon.hud.ServerReportHUD;
import com.example.addon.hud.StatisticsInformation;
import com.example.addon.hud.TimeThrottleHUD;
import com.example.addon.hud.TimmyIconHud;
import com.example.addon.hud.WaypearlMessengerHud;
import com.example.addon.utils.PingTracker;
import com.example.addon.utils.StorageHighlights;
import com.example.addon.utils.exploration.DungeonTunnelersLink;
import com.example.addon.modules.utility.Ahoy;
import com.example.addon.modules.exploration.Baromine;
import com.example.addon.modules.exploration.Gatekeeper;
import com.example.addon.modules.exploration.LandmarkAssistant;
import com.example.addon.hud.LandmarkHud;
import com.example.addon.modules.utility.Detonova;
import com.example.addon.modules.safety.DogTag;
import com.example.addon.modules.exploration.DungeonAssistant;
import com.example.addon.modules.exploration.EightToOne;
import com.example.addon.modules.movement.ElytraAssistant;
import com.example.addon.modules.safety.Graveyard;
import com.example.addon.modules.movement.Groundwork;
import com.example.addon.modules.movement.Handhold;
import com.example.addon.modules.visual.Handmold;
import com.example.addon.modules.visual.Illumood;
import com.example.addon.modules.visual.Illushine;
import com.example.addon.modules.exploration.InspectorGadget;
import com.example.addon.modules.inventory.Inventory101;
import com.example.addon.modules.exploration.LavaMarker;
import com.example.addon.modules.inventory.LootLens;
import com.example.addon.modules.utility.Manuscript;
import com.example.addon.modules.inventory.Mendbot;
import com.example.addon.modules.safety.Mobanom;
import com.example.addon.modules.safety.NeighbourhoodWatch;
import com.example.addon.modules.utility.Penpal;
import com.example.addon.modules.exploration.PortalMaker;
import com.example.addon.modules.exploration.Raidar;
import com.example.addon.modules.utility.Ringmaster;
import com.example.addon.modules.movement.RocketPilot;
import com.example.addon.modules.safety.SafetyNet;
import com.example.addon.modules.utility.ServerHealthcareSystem;
import com.example.addon.modules.exploration.SignScanner;
import com.example.addon.modules.movement.Skipper;
import com.example.addon.modules.visual.ThirdSight;
import com.example.addon.modules.safety.Threaturn;
import com.example.addon.modules.utility.Timethrottle;
import com.example.addon.modules.inventory.TotalDisposal;
import com.example.addon.modules.exploration.Tunnelers;
import com.example.addon.modules.utility.Tweaker;
import com.example.addon.modules.exploration.Waypearl;

import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.systems.hud.Hud;
import meteordevelopment.meteorclient.systems.hud.HudGroup;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Modules;

public class Tim extends MeteorAddon {
    public static final Logger LOG = LoggerFactory.getLogger(Tim.class);
    public static final Category CATEGORY = new Category("Tim");
    public static final HudGroup HUD_GROUP = new HudGroup("Tim");

    @Override
    public void onInitialize() {
        LOG.info("Initializing Tim - Trail Investigator Module");

        MeteorClient.EVENT_BUS.subscribe(PingTracker.INSTANCE);
        MeteorClient.EVENT_BUS.subscribe(StorageHighlights.INSTANCE);

        // Modules (A-Z)
        Modules modules = Modules.get();
        modules.add(new Ahoy());
        boolean hasBaritone = meteordevelopment.meteorclient.pathing.BaritoneUtils.IS_AVAILABLE;
        if (hasBaritone) modules.add(new Baromine());
        else LOG.warn("Baritone unavailable: Baromine, Inspector Gadget, Portal Maker and pathfinding features are disabled.");
        modules.add(new Gatekeeper());
        modules.add(new LandmarkAssistant());
        modules.add(new Detonova());
        modules.add(new DogTag());
        modules.add(new DungeonAssistant());
        modules.add(new EightToOne());
        modules.add(new ElytraAssistant());
        modules.add(new Graveyard());
        modules.add(new Groundwork());
        modules.add(new Handhold());
        modules.add(new Handmold());
        modules.add(new Illumood());
        modules.add(new Illushine());
        if (hasBaritone) modules.add(new InspectorGadget());
        modules.add(new Inventory101());
        modules.add(new LavaMarker());
        modules.add(new LootLens());
        modules.add(new Manuscript());
        modules.add(new Mendbot());
        modules.add(new Mobanom());
        modules.add(new NeighbourhoodWatch());
        modules.add(new Penpal());
        if (hasBaritone) modules.add(new PortalMaker());
        modules.add(new Raidar());
        modules.add(new Ringmaster());
        modules.add(new RocketPilot());
        modules.add(new SafetyNet());
        modules.add(new ServerHealthcareSystem());
        modules.add(new SignScanner());
        modules.add(new Skipper());
        modules.add(new ThirdSight());
        modules.add(new Threaturn());
        modules.add(new Timethrottle());
        modules.add(new TotalDisposal());
        modules.add(new Tunnelers());
        modules.add(new Tweaker());
        modules.add(new Waypearl());

        MeteorClient.EVENT_BUS.subscribe(new DungeonTunnelersLink());

        // HUD elements (A-Z)
        if (hasBaritone) Hud.get().register(BaromineHud.INFO);
        Hud.get().register(LandmarkHud.INFO);
        Hud.get().register(ChambersAssistantHud.INFO);
        Hud.get().register(CityAssistantHud.INFO);
        Hud.get().register(DetonovaHud.INFO);
        Hud.get().register(DungeonAssistantHud.INFO);
        Hud.get().register(DuraPanelHUD.INFO);
        Hud.get().register(EightToOneHUD.INFO);
        Hud.get().register(EndAssistantHud.INFO);
        Hud.get().register(GatekeeperHUD.INFO);
        Hud.get().register(InfoAssistantHud.INFO);
        Hud.get().register(LastSeenPlayerHud.INFO);
        Hud.get().register(LootLensHud.INFO);
        Hud.get().register(MotanceHud.INFO);
        Hud.get().register(NeighbourhoodWatchHUD.INFO);
        Hud.get().register(PortalStockHud.INFO);
        Hud.get().register(PositionHud.INFO);
        Hud.get().register(RocketPilotHud.INFO);
        Hud.get().register(SecondLifeHUD.INFO);
        Hud.get().register(ServerReportHUD.INFO);
        Hud.get().register(StatisticsInformation.INFO);
        Hud.get().register(TimeThrottleHUD.INFO);
        Hud.get().register(TimmyIconHud.INFO);
        Hud.get().register(WaypearlMessengerHud.INFO);
    }

    @Override
    public void onRegisterCategories() {
        Modules.registerCategory(CATEGORY);
    }

    @Override
    public String getPackage() {
        return "com.example.addon";
    }
}
