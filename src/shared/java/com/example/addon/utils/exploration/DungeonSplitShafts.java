package com.example.addon.utils.exploration;

import java.util.HashSet;
import java.util.Set;

import com.example.addon.utils.exploration.DungeonActivity.Cell;
import com.example.addon.utils.exploration.DungeonActivity.Evidence;
import com.example.addon.utils.exploration.DungeonActivity.Grid;
import com.example.addon.utils.exploration.DungeonActivity.Kind;
import com.example.addon.utils.exploration.DungeonActivity.Span;

final class DungeonSplitShafts {
    private enum Layer { ENCLOSED, OPEN, BLOCKED }
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int MAX_TRACE = 384;
    final Set<Span> sections = new HashSet<>();
    final Set<Span> gaps = new HashSet<>();

    void clear() {
        sections.clear();
        gaps.clear();
    }

    void trace(Evidence clue, Grid grid, int maxGap, int minDepth, boolean water) {
        if (clue.kind() != Kind.DUG) return;
        Span shaft = clue.shaft();
        if (shaft == null || shaft.minX() != shaft.maxX() || shaft.minZ() != shaft.maxZ()
            || shaft.minY() == shaft.maxY() || sections.contains(shaft)) return;
        int x = shaft.minX(), z = shaft.minZ();
        int bottom = shaft.minY(), top = shaft.maxY();
        // A forgiving detection can include the first open layer at the cave edge.
        Layer low = layer(grid, x, bottom, z, water);
        Layer high = layer(grid, x, top, z, water);
        if (low == Layer.OPEN) low = layer(grid, x, ++bottom, z, water);
        if (high == Layer.OPEN) high = layer(grid, x, --top, z, water);
        if (bottom > top || low != Layer.ENCLOSED || high != Layer.ENCLOSED) return;
        follow(grid, x, z, bottom, top, 1, maxGap, minDepth, water);
        follow(grid, x, z, top, bottom, -1, maxGap, minDepth, water);
    }

    private void follow(Grid grid, int x, int z, int start, int end, int step, int maxGap, int minDepth, boolean water) {
        Span previous = null;
        int gapStart = 0;
        int gapLength = 0;
        for (int distance = 1; distance <= MAX_TRACE; distance++) {
            int y = end + step * distance;
            Layer layer = layer(grid, x, y, z, water);
            if (gapLength > 0) {
                if (layer == Layer.BLOCKED) return;
                if (layer == Layer.OPEN) {
                    if (++gapLength > maxGap) return;
                } else {
                    start = y;
                    gapLength = 0;
                }
                continue;
            }
            if (layer == Layer.ENCLOSED) continue;
            int last = y - step;
            Span section = Span.between(x, start, z, x, last, z);
            if (previous != null) {
                if (Math.abs(last - start) + 1 < minDepth) return;
                sections.add(previous);
                sections.add(section);
                gaps.add(Span.between(x, gapStart, z, x, start - step, z));
            }
            if (layer == Layer.BLOCKED) return;
            previous = section;
            gapStart = y;
            gapLength = 1;
        }
    }

    private Layer layer(Grid grid, int x, int y, int z, boolean water) {
        Cell center = grid.at(x, y, z);
        if (center != Cell.AIR && !(water && center == Cell.WATER)) return Layer.BLOCKED;
        boolean enclosed = true;
        for (int[] side : SIDES) {
            Cell wall = grid.at(x + side[0], y, z + side[1]);
            if (wall == Cell.AIR || wall == Cell.WATER) enclosed = false;
            else if (!wall.solid()) return Layer.BLOCKED;
        }
        return enclosed ? Layer.ENCLOSED : Layer.OPEN;
    }
}
