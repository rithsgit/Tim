package com.example.addon.utils.exploration;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.example.addon.utils.exploration.DungeonActivity.Access;
import com.example.addon.utils.exploration.DungeonActivity.Cell;
import com.example.addon.utils.exploration.DungeonActivity.Evidence;
import com.example.addon.utils.exploration.DungeonActivity.Grid;
import com.example.addon.utils.exploration.DungeonActivity.Point;
import com.example.addon.utils.exploration.DungeonActivity.Room;
import com.example.addon.utils.exploration.DungeonActivity.Routes;
import com.example.addon.utils.exploration.DungeonActivity.Span;

final class DungeonProximity {
    enum Mode { Connected, Proximity, Both }
    record Search(Mode mode, int horizontal, int vertical) {}

    private record Start(int x, int y, int z, int dx, int dy, int dz, boolean boundary) {
        Evidence trace(Grid grid, Access access) {
            Cell backing = grid.at(x - dx, y - dy, z - dz);
            if (!backing.solid()) {
                if (backing != Cell.AIR || grid.at(x, y, z) != Cell.AIR) return null;
                // Start once where an open run enters the search area or narrows from a cave.
                if (!boundary && !narrows(grid)) return null;
            }
            if (dy != 0 && (backing == Cell.FILL || backing == Cell.COBBLE && grid.at(x, y, z) != Cell.AIR)) return null;
            Routes routes = new Routes(access);
            if (dy == 0) DungeonActivity.tunnel(grid, routes, x, y, z, dx, dz);
            else DungeonActivity.shaft(grid, routes, x, y, z, x + 3, z + 3, dy, null);
            return routes.all.isEmpty() ? null : routes.all.getFirst();
        }

        private boolean narrows(Grid grid) {
            for (int sign = -1; sign <= 1; sign += 2) {
                if (dx == 0 && grid.at(x + sign, y, z).solid()
                    && grid.at(x + sign, y - dy, z - dz) == Cell.AIR) return true;
                if (dz == 0 && grid.at(x, y, z + sign).solid()
                    && grid.at(x - dx, y - dy, z + sign) == Cell.AIR) return true;
            }
            return false;
        }
    }

    private final Set<Start> starts = new LinkedHashSet<>();
    private int cursor;
    private Point center;
    private Search search;

    Room update(Room room, Grid grid, Access access, Search settings) {
        if (!settings.equals(search) || !room.center().equals(center)) {
            starts.clear();
            cursor = 0;
            center = room.center();
            search = settings;
        }
        if (settings.mode == Mode.Connected || room.chests().isEmpty()) return room;
        Point corner = room.corner();
        int width = center.x() - corner.x(), depth = center.z() - corner.z();
        int rx = width + settings.horizontal, rz = depth + settings.horizontal;
        int columns = (2 * rx + 1) * (2 * rz + 1);
        // Spread terrain discovery over ticks. Only successful starts are retained and revalidated.
        for (int i = 0; i < Math.min(64, columns); i++) {
            int dx = cursor % (2 * rx + 1) - rx, dz = cursor / (2 * rx + 1) - rz;
            cursor = (cursor + 1) % columns;
            int outsideX = Math.max(0, Math.abs(dx) - width), outsideZ = Math.max(0, Math.abs(dz) - depth);
            int remaining = settings.horizontal * settings.horizontal - outsideX * outsideX - outsideZ * outsideZ;
            if (remaining < 0) continue;
            // Only probe open runs in the positive direction to avoid tracing both ends.
            boolean edgeX = dx <= -width && remaining < 2 * outsideX + 1;
            boolean edgeZ = dz <= -depth && remaining < 2 * outsideZ + 1;
            scanColumn(grid, access, center.x() + dx, center.z() + dz, corner.y(),
                outsideX == 0 && outsideZ == 0, edgeX, edgeZ);
        }

        Span interior = new Span(corner.x(), corner.y(), corner.z(), center.x() + width, corner.y() + 4, center.z() + depth);
        List<Evidence> selected = new ArrayList<>();
        if (settings.mode == Mode.Both) selected.addAll(room.routes());
        var iterator = starts.iterator();
        while (iterator.hasNext()) {
            Start start = iterator.next();
            Evidence route = start.trace(grid, access);
            if (route == null) {
                iterator.remove();
                continue;
            }
            if (route.path().stream().anyMatch(interior::intersects) || overlaps(route, selected)
                || settings.mode == Mode.Proximity && overlaps(route, room.routes())) continue;
            selected.add(new Evidence(route.kind(), route.point(), (route.points() + 1) / 2, route.path(), true));
        }
        return room.withRoutes(selected);
    }

    private void scanColumn(Grid grid, Access access, int x, int z, int floor, boolean inside, boolean edgeX, boolean edgeZ) {
        for (int y = floor - search.vertical; y <= floor + 4 + search.vertical; y++) {
            if (inside && y >= floor && y <= floor + 4) continue;
            Cell cell = grid.at(x, y, z);
            if (cell != Cell.AIR && cell != Cell.FILL && cell != Cell.COBBLE && !(access.water() && cell == Cell.WATER)) continue;
            int dy = y < floor ? -1 : 1;
            Cell end = grid.at(x, y - dy, z);
            if (end.solid() && end != Cell.FILL) {
                Cell next = grid.at(x, y + dy, z);
                if (next == Cell.AIR || next == Cell.FILL || next == Cell.COBBLE || access.water() && next == Cell.WATER)
                    consider(grid, access, new Start(x, y, z, 0, dy, 0, false));
            }
            if (cell != Cell.AIR) continue;
            if ((!inside || y > floor + 4) && grid.at(x, y + 1, z) == Cell.AIR
                && (y < floor || end == Cell.AIR) && grid.at(x - 1, y, z).solid() && grid.at(x, y, z - 1).solid())
                consider(grid, access, new Start(x, y, z, 0, 1, 0, y == floor - search.vertical));
            if (!grid.at(x, y - 1, z).solid()) continue;
            for (int sign = -1; sign <= 1; sign += 2) {
                if (grid.at(x + sign, y, z) == Cell.AIR && (sign > 0 || grid.at(x - sign, y, z).solid()))
                    consider(grid, access, new Start(x, y, z, sign, 0, 0, sign > 0 && edgeX));
                if (grid.at(x, y, z + sign) == Cell.AIR && (sign > 0 || grid.at(x, y, z - sign).solid()))
                    consider(grid, access, new Start(x, y, z, 0, 0, sign, sign > 0 && edgeZ));
            }
        }
    }

    private void consider(Grid grid, Access access, Start start) {
        if (!starts.contains(start) && start.trace(grid, access) != null) starts.add(start);
    }

    private static boolean overlaps(Evidence route, List<Evidence> others) {
        for (Evidence other : others) {
            if ((route.shaft() == null) != (other.shaft() == null)) continue;
            for (Span a : route.path()) for (Span b : other.path()) {
                if (a.intersects(b)) return true;
            }
        }
        return false;
    }
}
