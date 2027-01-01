package com.example.addon.modules.utility;

import java.util.Map;
import java.util.Set;

final class AhoyBookGoals {
    private AhoyBookGoals() {}

    static <T> int countMatches(Map<Map<T, Integer>, Integer> books, Set<T> targets, int minimumLevel) {
        int count = 0;
        for (var book : books.entrySet()) {
            if (targets.isEmpty() || targets.stream().anyMatch(enchantment ->
                book.getKey().getOrDefault(enchantment, 0) >= minimumLevel)) {
                count += book.getValue();
            }
        }
        return count;
    }
}
