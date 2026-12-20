package com.example.addon.utils.exploration;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.example.addon.utils.exploration.DungeonActivity.Cell;
import com.example.addon.utils.exploration.DungeonActivity.Evidence;
import com.example.addon.utils.exploration.DungeonActivity.Grid;
import com.example.addon.utils.exploration.DungeonActivity.Kind;
import com.example.addon.utils.exploration.DungeonActivity.Point;
import com.example.addon.utils.exploration.DungeonActivity.Room;
import com.example.addon.utils.exploration.DungeonActivity.Span;

public final class DungeonTunnelers {
    public enum Type { HOLE, LADDER, CRAWL, TUNNEL }
    public record Detections(Map<Point, Type> blocks, int holeDepth, int crawlLength, int tunnelLength, int ladderDepth) {
        public Detections(Map<Point, Type> blocks, int holeDepth, int crawlLength, int tunnelLength) {
            this(blocks, holeDepth, crawlLength, tunnelLength, holeDepth);
        }
    }

    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int[][] ADJACENT = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    private DungeonTunnelers() {}

    static Room apply(Room room, Grid grid, Detections detections, DungeonProximity.Search search) {
        return apply(room, grid, detections, search, true);
    }

    static Room apply(Room room, Grid grid, Detections detections, DungeonProximity.Search search, boolean water) {
        Point corner = room.corner(), center = room.center();
        int maxX = center.x() * 2 - corner.x(), maxZ = center.z() * 2 - corner.z();
        Map<Point, Type> eligible = detections.blocks();
        Map<Point, Boolean> validity = new HashMap<>();
        List<Evidence> routes = new ArrayList<>();
        Set<Point> seen = new HashSet<>();
        for (var entry : eligible.entrySet()) {
            Point start = entry.getKey();
            Type type = entry.getValue();
            if (!near(start, corner, maxX, maxZ, search.horizontal(), search.vertical())
                && !near(start, corner, maxX, maxZ, 4, 4)) continue;
            if (!seen.add(start)) continue;
            if (!validity.computeIfAbsent(start, p -> valid(grid, p, type, water))) continue;
            List<Point> component = new ArrayList<>();
            ArrayDeque<Point> queue = new ArrayDeque<>();
            queue.add(start);
            while (!queue.isEmpty()) {
                Point p = queue.removeFirst();
                component.add(p);
                for (int[] d : ADJACENT) {
                    if ((type == Type.HOLE || type == Type.LADDER) && (d[0] != 0 || d[2] != 0)) continue;
                    Point next = new Point(p.x() + d[0], p.y() + d[1], p.z() + d[2]);
                    if (eligible.get(next) == type && seen.add(next)
                        && validity.computeIfAbsent(next, q -> valid(grid, q, type, water))) queue.add(next);
                }
            }
            int minimum = switch (type) {
                case HOLE -> detections.holeDepth();
                case LADDER -> detections.ladderDepth();
                case CRAWL -> detections.crawlLength();
                case TUNNEL -> detections.tunnelLength();
            };
            if (component.size() < minimum) continue;
            boolean connected = component.stream().anyMatch(p -> touchesRoom(grid, p, corner, maxX, maxZ));
            if (search.mode() == DungeonProximity.Mode.Connected && !connected
                || search.mode() == DungeonProximity.Mode.Proximity && connected
                || !connected && component.stream().noneMatch(p -> near(p, corner, maxX, maxZ, search.horizontal(), search.vertical()))) continue;
            boolean shaft = type == Type.HOLE || type == Type.LADDER;
            int points = shaft ? component.size() < 6 ? 15 : 35 : 25;
            if (!connected) points = (points + 1) / 2;
            List<Span> path;
            if (shaft) {
                int minY = component.stream().mapToInt(Point::y).min().orElseThrow();
                int maxY = component.stream().mapToInt(Point::y).max().orElseThrow();
                start = component.stream().min(java.util.Comparator.comparingInt(p -> distance(p, corner, maxX, maxZ))).orElseThrow();
                path = List.of(new Span(start.x(), minY, start.z(), start.x(), maxY, start.z()));
            } else {
                start = component.stream().min(java.util.Comparator.comparingInt(p -> distance(p, corner, maxX, maxZ))).orElseThrow();
                path = component.stream().map(p -> new Span(p.x(), p.y(), p.z(), p.x(), p.y(), p.z())).toList();
            }
            routes.add(new Evidence(shaft ? Kind.DUG : Kind.TUNNEL, start, points, path, !connected));
        }
        return room.withRoutes(routes);
    }

    private static boolean valid(Grid grid, Point p, Type type, boolean water) {
        Cell cell = grid.at(p.x(), p.y(), p.z());
        if (cell != Cell.AIR && cell != Cell.WATER) return false;
        if (cell == Cell.WATER && !water && (type == Type.HOLE || type == Type.LADDER)) return false;
        if (type == Type.LADDER) {
            int walls = 0;
            boolean ladder = false;
            for (int[] side : SIDES) {
                Cell neighbour = grid.at(p.x() + side[0], p.y(), p.z() + side[1]);
                if (neighbour.solid()) walls++;
                if (neighbour == Cell.LADDER) ladder = true;
            }
            return ladder && walls >= 3;
        }
        if (type == Type.HOLE) {
            for (int[] side : SIDES)
                if (!grid.at(p.x() + side[0], p.y(), p.z() + side[1]).solid()) return false;
            return true;
        }

        if (type == Type.CRAWL) {
            if (!grid.at(p.x(), p.y() - 1, p.z()).solid() || !grid.at(p.x(), p.y() + 1, p.z()).solid()) return false;
            Cell north = grid.at(p.x(), p.y(), p.z() - 1), south = grid.at(p.x(), p.y(), p.z() + 1);
            Cell east = grid.at(p.x() + 1, p.y(), p.z()), west = grid.at(p.x() - 1, p.y(), p.z());
            if (unknown(north) || unknown(south) || unknown(east) || unknown(west)) return false;
            boolean n = north.solid(), s = south.solid(), e = east.solid(), w = west.solid();
            int walls = (n ? 1 : 0) + (s ? 1 : 0) + (e ? 1 : 0) + (w ? 1 : 0);
            if (walls == 4) return true;
            if (walls != 3 && !(walls == 2 && (n && s || e && w))) return false;
            return grid.at(p.x() - 1, p.y(), p.z() - 1).solid() && grid.at(p.x() + 1, p.y(), p.z() - 1).solid()
                && grid.at(p.x() - 1, p.y(), p.z() + 1).solid() && grid.at(p.x() + 1, p.y(), p.z() + 1).solid();
        }
        for (int size = 1; size <= 5; size++) {
            int height = size == 1 ? 2 : size;
            for (int ox = 0; ox < size; ox++) for (int oz = 0; oz < size; oz++) for (int oy = 0; oy < height; oy++)
                if (tunnelSlice(grid, p.x() - ox, p.y() - oy, p.z() - oz, size, height)) return true;
        }
        return false;
    }

    static Room supplement(Room room, Room extra) {
        List<Evidence> routes = new ArrayList<>(room.routes());
        for (Evidence e : extra.routes()) {
            Span shaft = e.shaft();
            if (shaft == null || e.kind() != Kind.FILLED
                && (e.kind() != Kind.DUG || shaft.minX() == shaft.maxX() && shaft.minZ() == shaft.maxZ())) continue;
            if (e.kind() == Kind.FILLED) {
                routes.removeIf(existing -> existing.kind() == Kind.DUG && existing.shaft() != null
                    && existing.path().stream().anyMatch(a -> e.path().stream().anyMatch(a::intersects)));
            }
            boolean duplicate = routes.stream().anyMatch(existing -> existing.shaft() != null
                && existing.path().stream().anyMatch(a -> e.path().stream().anyMatch(a::intersects)));
            if (!duplicate) routes.add(e);
        }
        return room.withRoutes(routes);
    }

    private static boolean tunnelSlice(Grid grid, int x, int y, int z, int size, int height) {
        for (int i = 0; i < size; i++) for (int j = 0; j < size; j++) {
            if (!grid.at(x + i, y - 1, z + j).solid() || !grid.at(x + i, y + height, z + j).solid()) return false;
            for (int h = 0; h < height; h++) {
                Cell cell = grid.at(x + i, y + h, z + j);
                if (cell != Cell.AIR && cell != Cell.WATER) return false;
            }
        }
        boolean n = true, s = true, e = true, w = true;
        for (int i = 0; i < size; i++) for (int h = 0; h < height; h++) {
            Cell north = grid.at(x + i, y + h, z - 1), south = grid.at(x + i, y + h, z + size);
            Cell west = grid.at(x - 1, y + h, z + i), east = grid.at(x + size, y + h, z + i);
            if (unknown(north) || unknown(south) || unknown(west) || unknown(east)) return false;
            n &= north.solid();
            s &= south.solid();
            w &= west.solid();
            e &= east.solid();
        }
        int walls = (n ? 1 : 0) + (s ? 1 : 0) + (e ? 1 : 0) + (w ? 1 : 0);
        return size >= 3 ? walls == 4 : walls == 3 || walls == 2 && (n && s || e && w);
    }

    private static boolean unknown(Cell cell) { return cell == Cell.UNKNOWN || cell == Cell.LOCAL_EDIT; }

    private static boolean near(Point p, Point corner, int maxX, int maxZ, int horizontal, int vertical) {
        int dx = Math.max(0, Math.max(corner.x() - p.x(), p.x() - maxX));
        int dz = Math.max(0, Math.max(corner.z() - p.z(), p.z() - maxZ));
        return dx * dx + dz * dz <= horizontal * horizontal
            && p.y() >= corner.y() - vertical && p.y() <= corner.y() + 4 + vertical;
    }

    private static int distance(Point p, Point corner, int maxX, int maxZ) {
        return Math.max(0, Math.max(corner.x() + 1 - p.x(), p.x() - maxX + 1))
            + Math.max(0, Math.max(corner.y() + 1 - p.y(), p.y() - corner.y() - 4))
            + Math.max(0, Math.max(corner.z() + 1 - p.z(), p.z() - maxZ + 1));
    }

    private static boolean touchesRoom(Grid grid, Point p, Point corner, int maxX, int maxZ) {
        if (distance(p, corner, maxX, maxZ) > 4) return false;
        Set<Point> seen = new HashSet<>();
        ArrayDeque<Point> queue = new ArrayDeque<>();
        queue.add(p);
        seen.add(p);
        while (!queue.isEmpty()) {
            Point q = queue.removeFirst();
            if (distance(q, corner, maxX, maxZ) == 0) return true;
            for (int[] d : ADJACENT) {
                Point next = new Point(q.x() + d[0], q.y() + d[1], q.z() + d[2]);
                if (Math.abs(next.x() - p.x()) + Math.abs(next.y() - p.y()) + Math.abs(next.z() - p.z()) > 4
                    || !seen.add(next)) continue;
                Cell cell = grid.at(next.x(), next.y(), next.z());
                if (cell == Cell.AIR || cell == Cell.WATER) queue.add(next);
            }
        }
        return false;
    }
}
