package com.example.addon.modules.inventory;

import java.util.HashSet;
import java.util.Set;

final class ShiftDrag<S> {
    private final S source;
    private final Set<Integer> visited = new HashSet<>();

    ShiftDrag(S source, int clickedSlot) {
        this.source = source;
        visited.add(clickedSlot); // Vanilla handles the initial Shift-click.
    }

    boolean visit(S inventory, int slot) {
        return inventory == source && visited.add(slot);
    }
}
