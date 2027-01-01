package com.example.addon.utils.movement;

import java.util.List;
import java.util.function.Predicate;

/** Remaining destinations in route order, including the current goal during a water handoff. */
final class PathCandidates<T> {
    private List<T> remaining = List.of();

    void reset(List<T> destinations) {
        remaining = List.copyOf(destinations);
    }

    List<T> remaining() {
        return remaining;
    }

    T current() {
        return remaining.getFirst();
    }

    int advance(Predicate<T> valid) {
        int next = 1;
        while (next < remaining.size() && !valid.test(remaining.get(next))) next++;
        remaining = remaining.subList(next, remaining.size());
        return next - 1;
    }
}
