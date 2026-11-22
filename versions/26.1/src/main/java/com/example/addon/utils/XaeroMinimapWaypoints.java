package com.example.addon.utils;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/**
 * Reflection bridge that adds and removes temporary waypoints on Xaero's Minimap.
 * Xaero's Minimap is an optional runtime dependency, so every call degrades to a no-op when it is missing or its API differs.
 */
public final class XaeroMinimapWaypoints {
    public record Handle(Object waypointSet, Object waypoint) {}

    private static boolean initialized;
    private static boolean available;

    private static Object minimapModule;
    private static Method getCurrentSession;
    private static Method getWorldManager;
    private static Method getDimensionHelper;
    private static Method getDimensionDivision;
    private static Method getCurrentWorld;
    private static Method getCurrentWaypointSet;
    private static Method addWaypoint;
    private static Method removeWaypoint;
    private static Constructor<?> waypointConstructor;
    private static Class<? extends Enum> colorClass;
    private static Object purposeNormal;

    private XaeroMinimapWaypoints() {}

    public static synchronized boolean isAvailable() {
        init();
        return available;
    }

    /**
     * Adds a temporary waypoint to the current Xaero minimap world, or returns null if it could not be created.
     * The coordinates are those of the dimension the player is in; they are rescaled when the minimap is showing
     * another dimension's waypoints (e.g. the Overworld set while in the Nether) so the waypoint still points at the same spot.
     */
    @SuppressWarnings("unchecked")
    public static Handle addTemporary(int x, int y, int z, String name, String initials, String colorName) {
        if (!isAvailable()) return null;
        try {
            Object session = getCurrentSession.invoke(minimapModule);
            if (session == null) return null;
            Object world = getCurrentWorld.invoke(getWorldManager.invoke(session));
            if (world == null) return null;
            Object set = getCurrentWaypointSet.invoke(world);
            if (set == null) return null;

            double division = (double) getDimensionDivision.invoke(getDimensionHelper.invoke(session), world);
            int worldX = (int) Math.floor(x * division);
            int worldZ = (int) Math.floor(z * division);

            Object color = Enum.valueOf(colorClass, colorName);
            Object waypoint = waypointConstructor.newInstance(worldX, y, worldZ, name, initials, color, purposeNormal, true, true);
            addWaypoint.invoke(set, waypoint);
            return new Handle(set, waypoint);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void remove(Handle handle) {
        if (handle == null || !isAvailable()) return;
        try {
            removeWaypoint.invoke(handle.waypointSet(), handle.waypoint());
        } catch (Throwable ignored) {}
    }

    @SuppressWarnings("unchecked")
    private static void init() {
        if (initialized) return;
        initialized = true;
        try {
            Class<?> modules = Class.forName("xaero.hud.minimap.BuiltInHudModules");
            minimapModule = modules.getField("MINIMAP").get(null);
            getCurrentSession = Class.forName("xaero.hud.module.HudModule").getMethod("getCurrentSession");

            Class<?> sessionClass = Class.forName("xaero.hud.minimap.module.MinimapSession");
            getWorldManager = sessionClass.getMethod("getWorldManager");

            getCurrentWorld = Class.forName("xaero.hud.minimap.world.MinimapWorldManager").getMethod("getCurrentWorld");
            Class<?> worldClass = Class.forName("xaero.hud.minimap.world.MinimapWorld");
            getCurrentWaypointSet = worldClass.getMethod("getCurrentWaypointSet");
            getDimensionHelper = sessionClass.getMethod("getDimensionHelper");
            getDimensionDivision = Class.forName("xaero.hud.minimap.world.MinimapDimensionHelper")
                .getMethod("getDimensionDivision", worldClass);

            Class<?> waypointClass = Class.forName("xaero.common.minimap.waypoints.Waypoint");
            Class<?> setClass = Class.forName("xaero.hud.minimap.waypoint.set.WaypointSet");
            addWaypoint = setClass.getMethod("add", waypointClass);
            removeWaypoint = setClass.getMethod("remove", waypointClass);

            colorClass = (Class<? extends Enum>) Class.forName("xaero.hud.minimap.waypoint.WaypointColor");
            Class<?> purposeClass = Class.forName("xaero.hud.minimap.waypoint.WaypointPurpose");
            purposeNormal = Enum.valueOf((Class<? extends Enum>) purposeClass, "NORMAL");

            // (x, y, z, name, initials, color, purpose, temporary, yIncluded)
            waypointConstructor = waypointClass.getConstructor(
                int.class, int.class, int.class, String.class, String.class, colorClass, purposeClass, boolean.class, boolean.class);
            available = true;
        } catch (Throwable ignored) {
            available = false;
        }
    }
}
