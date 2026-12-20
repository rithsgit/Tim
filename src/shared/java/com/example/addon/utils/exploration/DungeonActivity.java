package com.example.addon.utils.exploration;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.function.Predicate;

public final class DungeonActivity {
    private DungeonActivity() {}

    public static final int MIN_SHAFT_DEPTH = 3;
    private static final int FULL_SHAFT_DEPTH = 6;

    public record Access(int depth, int radius, int length, boolean forgiving, boolean water) {}

    public enum Sensitivity {
        Strict(new Access(6, 4, 6, false, false)),
        Balanced(new Access(3, 8, 4, true, true)),
        Sensitive(new Access(3, 12, 3, true, true));

        public final Access settings;
        Sensitivity(Access settings) { this.settings = settings; }
    }

    // A missing spawner cannot also have active spawner mobs.
    public static final int MAX_SCORE = Kind.FARM.points + Math.max(Kind.BROKEN.points, Kind.ACTIVE.points)
        + Kind.ROOM_LIGHT.points + Kind.UTILITY.points + Kind.ENDER_CHEST.points
        + Kind.DUG.points + Kind.FILLED.points + Kind.TUNNEL.points;

    public enum Kind {
        FARM("farm", 80, 0x4080ff),
        BROKEN("broken-spawner", 60, 0xff4040),
        ROOM_LIGHT("room-light", 50, 0x40ff70),
        UTILITY("player-block", 25, 0xffaa70),
        ENDER_CHEST("ender-chest", 50, 0xc060ff),
        DUG("dug-shaft", 35, 0xff9020),
        FILLED("filled-shaft", 35, 0xffdc20),
        TUNNEL("player-tunnel", 25, 0x20e0ff),
        ACTIVE("active-spawner", 25, 0xb060ff);

        public final String id;
        public final int points, rgb;

        Kind(String id, int points, int rgb) {
            this.id = id;
            this.points = points;
            this.rgb = rgb;
        }
    }

    public enum Cell {
        UNKNOWN, LOCAL_EDIT, AIR, SOLID, OTHER, COBBLE, MOSSY, SPAWNER, CHEST, TORCH, PLAYER_BLOCK, ENDER_CHEST, FILL, WATER, HOPPER, LADDER;

        public boolean masonry() { return this == COBBLE || this == MOSSY; }
        boolean solid() { return this == SOLID || this == FILL || masonry(); }
    }

    @FunctionalInterface
    public interface Grid {
        Cell at(int x, int y, int z);
    }

    @FunctionalInterface
    public interface Masonry {
        boolean at(int x, int y, int z);
    }

    public static void scanSection(Masonry local, Grid grid, int left, int bottom, int top, int back, List<Room> rooms) {
        for (int y = 0; y < 16 && bottom + y < top; y++) {
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                if (!local.at(x, y, z)) continue;
                // An entrance can replace the corner wall. Check the two wall runs instead.
                if (y < 15 && x < 15 && z < 15 && (local.at(x + 1, y + 1, z + 1)
                    || (!local.at(x + 1, y + 1, z) && !local.at(x, y + 1, z + 1)))) continue;
                Room room = inspect(grid, left + x, bottom + y, back + z);
                if (room != null && !room.chests().isEmpty()) rooms.add(room);
            }
        }
    }

    public record Point(int x, int y, int z) {}

    public static boolean awaitingLoot(List<Room> rooms, Point spawner, Predicate<Point> needsInspection) {
        for (Room room : rooms) {
            if (room.center.equals(spawner) && room.chests.stream().anyMatch(needsInspection)) return true;
        }
        return false;
    }

    public static boolean recognizedSpawner(Grid grid, int x, int y, int z) {
        if (grid.at(x, y, z) != Cell.SPAWNER) return false;
        for (int w = 8; w >= 6; w -= 2) {
            for (int d = 8; d >= 6; d -= 2) {
                if (matches(grid, x - w / 2, y - 1, z - d / 2, w, d)) return true;
            }
        }
        return false;
    }

    // Both endpoints are inclusive block coordinates, regardless of travel direction.
    public record Span(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        boolean intersects(Span other) {
            return minX <= other.maxX && maxX >= other.minX && minY <= other.maxY && maxY >= other.minY
                && minZ <= other.maxZ && maxZ >= other.minZ;
        }

        static Span between(int x, int y, int z, int ex, int ey, int ez) {
            return new Span(Math.min(x, ex), Math.min(y, ey), Math.min(z, ez),
                Math.max(x, ex), Math.max(y, ey), Math.max(z, ez));
        }
    }

    public record Evidence(Kind kind, Point point, int points, List<Span> path, boolean nearby) {
        public Evidence(Kind kind, Point point) { this(kind, point, kind.points, List.of(), false); }
        public Evidence(Kind kind, Point point, int points, List<Span> path) { this(kind, point, points, path, false); }
        public Evidence { path = List.copyOf(path); }

        public String label() { return (nearby ? "nearby " : "") + kind.id.replace('-', ' '); }

        public Span shaft() {
            return !path.isEmpty() && (kind == Kind.DUG || kind == Kind.FILLED) ? path.getFirst() : null;
        }
    }
    public record Room(Point corner, Point center, List<Evidence> evidence, List<Point> chests,
                       List<Evidence> routes, String diagnostics) {
        public Room refresh(Grid grid, Access access) {
            return inspect(grid, corner.x, corner.y, corner.z, access);
        }

        Room withRoutes(List<Evidence> selected) {
            return new Room(corner, center, scoreClues(evidence, selected), chests, List.copyOf(selected), diagnostics);
        }

        public int score() {
            int total = 0;
            for (Evidence e : evidence) total += e.points;
            return total;
        }

        public Room enabled(Predicate<Kind> enabled) {
            return new Room(corner, center, evidence.stream().filter(e -> enabled.test(e.kind)).toList(), chests,
                routes.stream().filter(e -> enabled.test(e.kind)).toList(), diagnostics);
        }

        public Room loot(int minimum, Predicate<Kind> enabled, Predicate<Point> present, Predicate<Point> activeSpawner) {
            List<Point> remaining = chests.stream().filter(present).toList();
            if (remaining.isEmpty()) return null;
            // Mob proximity is live, not part of the cached structural scan.
            Room filtered = enabled(k -> k != Kind.ACTIVE && enabled.test(k));
            List<Evidence> clues = filtered.evidence;
            if (enabled.test(Kind.ACTIVE) && evidence.stream().noneMatch(e -> e.kind == Kind.BROKEN)
                && activeSpawner.test(center)) {
                var active = new ArrayList<>(clues);
                active.add(new Evidence(Kind.ACTIVE, center));
                active.sort(Comparator.comparingInt(Evidence::points).reversed());
                clues = List.copyOf(active);
            }
            Room result = new Room(corner, center, clues, remaining, filtered.routes, diagnostics);
            return result.score() >= minimum ? result : null;
        }
    }

    // Anchor at the north-west floor corner. Vanilla monster rooms have 5 or 7 interior blocks per axis.
    public static Room inspect(Grid grid, int x, int y, int z) {
        return inspect(grid, x, y, z, Sensitivity.Balanced.settings);
    }

    static Room inspect(Grid grid, int x, int y, int z, Access access) {
        if (!grid.at(x, y, z).masonry()
            || (!grid.at(x + 1, y + 1, z).masonry() && !grid.at(x, y + 1, z + 1).masonry())
            || grid.at(x + 1, y + 1, z + 1).masonry()) return null;

        for (int w = 8; w >= 6; w -= 2) {
            for (int d = 8; d >= 6; d -= 2) {
                if (matches(grid, x, y, z, w, d)) return classify(grid, x, y, z, w, d, access);
            }
        }
        return null;
    }

    private static boolean matches(Grid g, int x, int y, int z, int w, int d) {
        // Require support on all four sides so a smaller footprint cannot fit inside a larger room.
        int north = 0, south = 0, west = 0, east = 0;
        for (int i = 1; i < w; i++) {
            if (g.at(x + i, y + 1, z).masonry()) north++;
            if (g.at(x + i, y + 1, z + d).masonry()) south++;
        }
        // Allow a three-block doorway even on a five-block interior wall.
        if (north < w - 4 || south < w - 4) return false;
        for (int j = 1; j < d; j++) {
            if (g.at(x, y + 1, z + j).masonry()) west++;
            if (g.at(x + w, y + 1, z + j).masonry()) east++;
        }
        if (west < d - 4 || east < d - 4) return false;
        int floor = 0, moss = 0, walls = 0, open = 0;
        for (int i = 0; i <= w; i++) {
            for (int j = 0; j <= d; j++) {
                Cell base = g.at(x + i, y, z + j);
                Cell low = g.at(x + i, y + 1, z + j);
                Cell high = g.at(x + i, y + 2, z + j);
                if (base == Cell.UNKNOWN || low == Cell.UNKNOWN || high == Cell.UNKNOWN) return false;
                if (base.masonry()) floor++;
                if (base == Cell.MOSSY) moss++;
                if (i == 0 || j == 0 || i == w || j == d) {
                    if (low.masonry() && high.masonry()) walls++;
                } else {
                    if (low == Cell.SPAWNER && (i != w / 2 || j != d / 2)) return false;
                    if (high == Cell.AIR || high == Cell.TORCH || high == Cell.WATER) open++;
                }
            }
        }
        return moss >= 5 && floor * 4 >= 3 * (w + 1) * (d + 1)
            && walls * 4 >= 3 * (2 * w + 2 * d) && open * 4 >= 3 * (w - 1) * (d - 1);
    }

    private static List<Evidence> scoreClues(List<Evidence> evidence, List<Evidence> routes) {
        var clues = new EnumMap<Kind, Evidence>(Kind.class);
        for (Evidence e : evidence) if (e.path.isEmpty()) clues.put(e.kind, e);
        for (Evidence e : routes) {
            clues.merge(e.kind, e, (a, b) -> {
                if (a.nearby != b.nearby) return a.nearby ? b : a;
                return a.points >= b.points ? a : b;
            });
        }
        return clues.values().stream().sorted(Comparator.comparingInt(Evidence::points).reversed()).toList();
    }

    private static Room classify(Grid g, int x, int y, int z, int w, int d, Access access) {
        var hits = new EnumMap<Kind, Point>(Kind.class);
        var evidence = new ArrayList<Evidence>();
        var routes = new Routes(access);
        var chests = new ArrayList<Point>();
        Point center = new Point(x + w / 2, y + 1, z + d / 2);
        Cell middle = g.at(center.x, center.y, center.z);
        boolean spawner = middle == Cell.SPAWNER;
        if (!spawner && middle != Cell.LOCAL_EDIT) hits.put(Kind.BROKEN, center);
        Point hopper = null;
        int water = 0;
        for (int i = 1; i < w; i++) {
            for (int j = 1; j < d; j++) {
                int px = x + i, pz = z + j;
                for (int h = -1; h <= 4; h++) {
                    Cell cell = g.at(px, y + h, pz);
                    if (h >= 1 && cell == Cell.CHEST) chests.add(new Point(px, y + h, pz));
                    if (h > 2) continue;
                    if (cell == Cell.HOPPER) hopper = new Point(px, y + h, pz);
                    if (cell == Cell.WATER) water++;
                }
                shaft(g, routes, px, y + 5, pz, x + w + 1, z + d + 1, 1, null);
                shaft(g, routes, px, y, pz, x + w, z + d, -1, null);
            }
        }
        for (int i = 0; i <= w; i++) {
            for (int j = 0; j <= d; j++) {
                for (int h = 0; h <= 4; h++) {
                    int px = x + i, py = y + h, pz = z + j;
                    Cell cell = g.at(px, py, pz);
                    if (cell == Cell.TORCH) hits.putIfAbsent(Kind.ROOM_LIGHT, new Point(px, py, pz));
                    else if (cell == Cell.PLAYER_BLOCK || cell == Cell.HOPPER)
                        hits.putIfAbsent(Kind.UTILITY, new Point(px, py, pz));
                    else if (cell == Cell.ENDER_CHEST) hits.putIfAbsent(Kind.ENDER_CHEST, new Point(px, py, pz));
                }
            }
        }
        if (hopper != null && water >= 3) hits.put(Kind.FARM, hopper);
        for (int i = 1; i < w; i++) {
            wallAccess(g, routes, x + i, y, z, 0, -1);
            wallAccess(g, routes, x + i, y, z + d, 0, 1);
        }
        for (int j = 1; j < d; j++) {
            wallAccess(g, routes, x, y, z + j, -1, 0);
            wallAccess(g, routes, x + w, y, z + j, 1, 0);
        }
        hits.forEach((kind, point) -> evidence.add(new Evidence(kind, point)));
        return new Room(new Point(x, y, z), center, scoreClues(evidence, routes.all), List.copyOf(chests),
            List.copyOf(routes.all), routes.diagnostics());
    }

    static final class Routes {
        final Access access;
        final List<Evidence> all = new ArrayList<>();
        int shortTunnel, shallowShaft;

        Routes(Access access) { this.access = access; }

        String diagnostics() {
            String text = "";
            if (shortTunnel > 0) text += " | Tunnel too short " + shortTunnel + "/" + access.length;
            if (shallowShaft > 0) text += " | Shaft too shallow " + shallowShaft + "/" + access.depth;
            return text;
        }
    }

    private static void wallAccess(Grid g, Routes routes, int x, int y, int z, int dx, int dz) {
        // A vertical entrance can replace the top of the wall itself, without a side passage.
        Cell opening = g.at(x, y + 4, z);
        if ((opening == Cell.AIR || routes.access.water && opening == Cell.WATER)
            && g.at(x - dx, y + 4, z - dz) == Cell.AIR) {
            shaft(g, routes, x, y + 5, z, x + 3, z + 3, 1, null);
        }
        tunnel(g, routes, x, y + 1, z, dx, dz);
        for (int h = y + 2; h <= y + 4; h++) {
            if (g.at(x, h, z) == Cell.AIR && g.at(x, h - 1, z).solid())
                tunnel(g, routes, x, h, z, dx, dz);
        }
        int radius = routes.access.radius;
        if (radius == 0) return;
        // Follow a two-high opening out of the wall, never through solid rock to an unrelated hole.
        for (int h = y + 1; h <= y + 3; h++) {
            for (int step = 0; step <= radius; step++) {
                int px = x + step * dx, pz = z + step * dz;
                if (g.at(px, h, pz) != Cell.AIR || g.at(px, h + 1, pz) != Cell.AIR) break;
                if (step == 0) continue;
                boolean up = shaftCell(g.at(px, h + 2, pz), false, routes.access);
                boolean down = h == y + 1 && shaftCell(g.at(px, h - 1, pz), true, routes.access);
                if (!up && !down) continue;
                Span connector = Span.between(x, h, z, px, h + 1, pz);
                if (up) shaft(g, routes, px, h + 2, pz, px + 3, pz + 3, 1, connector);
                if (down) shaft(g, routes, px, h - 1, pz, px + 3, pz + 3, -1, connector);
            }
        }
    }

    private static boolean shaftCell(Cell cell, boolean floor, Access access) {
        return cell == Cell.AIR || (access.water && cell == Cell.WATER) || cell == Cell.FILL || (!floor && cell == Cell.COBBLE);
    }

    private static final int[][] DIRECTIONS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    static void shaft(Grid g, Routes routes, int x, int y, int z,
                              int right, int south, int direction, Span connector) {
        Access access = routes.access;
        // Cobblestone in the room floor is native masonry, not proof of a breach.
        boolean floor = direction < 0;
        Cell first = g.at(x, y, z);
        if (!shaftCell(first, floor, access)) return;
        boolean open = first == Cell.AIR || first == Cell.WATER;
        int endX = x, endZ = z;
        while (endX < x + 2 && sameEntrance(g.at(endX + 1, y, z), floor, open, access)) endX++;
        while (endZ < z + 2 && sameEntrance(g.at(x, y, endZ + 1), floor, open, access)) endZ++;
        if (endX >= right || endZ >= south) return;
        Point start = new Point(x, y, z);
        List<Span> turns = null;
        int segmentY = y;
        boolean wide = endX == x + 2 || endZ == z + 2;
        boolean filled = false;
        int depth = 0;
        int irregularities = 0;
        // A wider opening or unknown terrain ends the run; it cannot erase validated layers.
        layers: for (; depth < 32; depth++) {
            int h = y + direction * depth;
            boolean entrance = floor && depth == 0;
            int cells = 0;
            boolean layerFilled = false;
            for (int i = x; i <= endX; i++) {
                for (int j = z; j <= endZ; j++) {
                    Cell cell = g.at(i, h, j);
                    if (shaftCell(cell, entrance, access)) {
                        cells++;
                        if (cell == Cell.FILL || cell == Cell.COBBLE) layerFilled = true;
                    } else if (!cell.solid()) break layers;
                }
            }
            if (cells == 0) {
                if (!access.forgiving || x != endX || z != endZ || depth == 0
                    || g.at(x, h, z) != Cell.SOLID || !shaftCell(g.at(x, h + direction, z), false, access)) break;
                layerFilled = true;
            }
            int nextX = x, nextZ = z;
            // A stagger needs a connected elbow, not just another hole in the next column.
            if (access.forgiving && cells == 1 && x == endX && z == endZ && depth > 0
                && g.at(x, h + direction, z) == Cell.SOLID && g.at(x, h, z) == Cell.AIR) {
                for (int[] delta : DIRECTIONS) {
                    int nx = x + delta[0], nz = z + delta[1];
                    if (g.at(nx, h, nz) != Cell.AIR || g.at(nx, h + direction, nz) != Cell.AIR
                        || !g.at(nx, h - direction, nz).solid()) continue;
                    nextX = nx;
                    nextZ = nz;
                    for (int[] side : DIRECTIONS) {
                        int tx = nx + side[0], tz = nz + side[1];
                        if (tx != x || tz != z) irregularities += wallGap(g.at(tx, h, tz), false, false);
                    }
                    irregularities--; // The opening to the next column is not a missing wall.
                    break;
                }
            }
            irregularities += (endX - x + 1) * (endZ - z + 1) - cells;
            int margin = wide ? 1 : 0;
            for (int i = x - margin; i <= endX + margin; i++) {
                irregularities += wallGap(g.at(i, h, z - 1), entrance, layerFilled);
                irregularities += wallGap(g.at(i, h, endZ + 1), entrance, layerFilled);
            }
            for (int j = z; j <= endZ; j++) {
                irregularities += wallGap(g.at(x - 1, h, j), entrance, layerFilled);
                irregularities += wallGap(g.at(endX + 1, h, j), entrance, layerFilled);
            }
            if (irregularities > (access.forgiving ? 1 : 0)) break;
            if (nextX != x || nextZ != z) {
                if (turns == null) turns = new ArrayList<>();
                turns.add(Span.between(x, segmentY, z, x, h, z));
                segmentY = h;
                x = endX = nextX;
                z = endZ = nextZ;
            }
            filled |= layerFilled;
        }
        if (depth < access.depth) {
            routes.shallowShaft = Math.max(routes.shallowShaft, depth);
            return;
        }
        Kind kind = filled ? Kind.FILLED : Kind.DUG;
        int points = depth < FULL_SHAFT_DEPTH ? 15 : kind.points;
        Span column = Span.between(x, segmentY, z, endX, y + direction * (depth - 1), endZ);
        List<Span> path = turns == null ? new ArrayList<>() : turns;
        path.add(column);
        if (!floor && turns != null) java.util.Collections.reverse(path);
        if (connector != null) path.add(connector);
        for (Evidence existing : routes.all) {
            if (existing.shaft() != null && existing.shaft().equals(path.getFirst())) return;
        }
        routes.all.add(new Evidence(kind, start, points, path));
    }

    private static boolean sameEntrance(Cell cell, boolean floor, boolean open, Access access) {
        return shaftCell(cell, floor, access) && (cell == Cell.AIR || cell == Cell.WATER) == open;
    }

    private static int wallGap(Cell cell, boolean floor, boolean filled) {
        if (cell == Cell.UNKNOWN || cell == Cell.LOCAL_EDIT) return 2;
        return cell.solid() && (!filled || cell != Cell.FILL && (floor || cell != Cell.COBBLE)) ? 0 : 1;
    }

    static void tunnel(Grid g, Routes routes, int x, int y, int z, int dx, int dz) {
        Cell first = g.at(x, y, z);
        if (first != Cell.AIR && first != Cell.FILL) return;
        int sx = Math.abs(dz), sz = Math.abs(dx);
        if (g.at(x - sx, y, z - sz) == Cell.AIR) return;
        int width = 1;
        while (width < 3 && g.at(x + width * sx, y, z + width * sz) == Cell.AIR) width++;
        int height = 1;
        while (height < 3 && g.at(x, y + height, z) == Cell.AIR) height++;
        if (width > height) return;
        Point start = new Point(x, y, z);
        if (height == 3 && width == 1) {
            for (int slope : new int[]{1, -1}) {
                List<Span> steps = new ArrayList<>();
                for (int i = 0; i < 32; i++) {
                    int px = x + i * dx, pz = z + i * dz, py = y + i * slope;
                    if (g.at(px, py, pz) != Cell.AIR || g.at(px, py + 1, pz) != Cell.AIR
                        || g.at(px, py + 2, pz) != Cell.AIR || !g.at(px, py - 1, pz).solid()
                        || !g.at(px, py + 3, pz).solid() || !g.at(px - sx, py, pz - sz).solid()
                        || !g.at(px + sx, py, pz + sz).solid()) break;
                    steps.add(new Span(px, py, pz, px, py + 2, pz));
                }
                if (steps.size() >= routes.access.length) {
                    routes.all.add(new Evidence(Kind.TUNNEL, start, Kind.TUNNEL.points, steps));
                    return;
                }
            }
        }
        List<Span> path = new ArrayList<>();
        int length = 0, gaps = 0, clear = 0;
        int segmentX = x, segmentZ = z;
        boolean turned = false;
        trace: for (; length < 32; length++) {
            for (Span previous : path) {
                if (x >= previous.minX && x <= previous.maxX && z >= previous.minZ && z <= previous.maxZ) break trace;
            }
            int air = 0;
            for (int i = 0; i < width; i++) {
                int px = x + i * sx, pz = z + i * sz;
                if (!g.at(px, y - 1, pz).solid() || !g.at(px, y + height, pz).solid()) {
                    air = -1;
                    break;
                }
                for (int j = 0; j < height; j++) {
                    Cell cell = g.at(px, y + j, pz);
                    if (cell == Cell.AIR) air++;
                    else if (cell != Cell.FILL && cell != Cell.COBBLE) {
                        air = -1;
                        break;
                    }
                }
                if (air < 0) break;
            }
            if (air < 0) break;
            Cell left = g.at(x - sx, y, z - sz), right = g.at(x + width * sx, y, z + width * sz);
            if (left == Cell.UNKNOWN || right == Cell.UNKNOWN || left == Cell.LOCAL_EDIT || right == Cell.LOCAL_EDIT) break;
            int turn = 0;
            if (width == 1 && length > 0 && g.at(x + dx, y, z + dz).solid()
                && (left == Cell.AIR ^ right == Cell.AIR)) turn = left == Cell.AIR ? -1 : 1;
            if (turn == 0) {
                gaps += (left.solid() ? 0 : 1) + (right.solid() ? 0 : 1);
                if (gaps > (routes.access.forgiving ? 1 : 0)) break;
            }
            if (air > 0) clear++;
            if (turn != 0) {
                path.add(Span.between(segmentX, y, segmentZ, x, y + height - 1, z));
                dx = turn * sx;
                dz = turn * sz;
                sx = Math.abs(dz);
                sz = Math.abs(dx);
                segmentX = x + dx;
                segmentZ = z + dz;
            }
            turned = turn != 0;
            x += dx;
            z += dz;
        }
        if (length < routes.access.length || clear < 2) {
            if (length < routes.access.length) routes.shortTunnel = Math.max(routes.shortTunnel, length);
            return;
        }
        if (!turned) path.add(Span.between(segmentX, y, segmentZ, x - dx + (width - 1) * sx,
            y + height - 1, z - dz + (width - 1) * sz));
        routes.all.add(new Evidence(Kind.TUNNEL, start, Kind.TUNNEL.points, path));
    }
}
