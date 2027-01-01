package com.example.addon.utils.inventory;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

public final class ContentSummary {
    private ContentSummary() {}

    public static <T, K> Result<T> summarize(Iterable<T> contents, Predicate<T> present, Function<T, K> itemType) {
        Map<K, Counter<T>> counts = new LinkedHashMap<>();
        for (T item : contents) {
            if (!present.test(item)) continue;
            Counter<T> counter = counts.computeIfAbsent(itemType.apply(item), key -> new Counter<>(item));
            counter.slots++;
        }
        Counter<T> best = null;
        for (Counter<T> counter : counts.values()) {
            if (best == null || counter.slots > best.slots) best = counter;
        }
        return new Result<>(best == null ? null : best.item, counts.size() > 2);
    }

    private static final class Counter<T> {
        private final T item;
        private int slots;

        private Counter(T item) {
            this.item = item;
        }
    }

    public record Result<T>(T dominant, boolean mixed) {}
}
