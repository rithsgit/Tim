package com.example.addon.utils.movement;

import com.example.addon.modules.movement.RocketPilot.FlightPattern;

public record MapApproach(int x, int z, FlightPattern destination) {
    public static MapApproach start(int x, int z, FlightPattern action, boolean lastWasCircle) {
        FlightPattern destination = switch (action) {
            case Grid -> lastWasCircle ? FlightPattern.Circle : FlightPattern.Grid;
            case Manual, Drunk, AreaScout -> action;
            default -> throw new IllegalArgumentException("Unsupported map flight: " + action);
        };
        return new MapApproach(x, z, destination);
    }

    public String departureMessage(double playerX, double playerZ) {
        long blocks = Math.round(Math.hypot(x - playerX, z - playerZ));
        return "Flying towards waypoint, Aprox " + blocks + " blocks away.";
    }

    public boolean reached(double playerX, double playerZ, int radius) {
        double dx = x - playerX, dz = z - playerZ;
        return dx * dx + dz * dz <= (double) radius * radius;
    }
}
