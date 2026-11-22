package com.example.addon.modules.utility;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AhoyBookGoalsTest {
    private static final Map<Map<String, Integer>, Integer> BOOKS = Map.of(
        Map.of("mending", 1), 2,
        Map.of("unbreaking", 3, "lure", 2), 1,
        Map.of("unbreaking", 2), 3,
        Map.of(), 1
    );

    @Test
    void emptySelectionCountsEveryBook() {
        assertEquals(7, AhoyBookGoals.countMatches(BOOKS, Set.of(), 3));
    }

    @Test
    void countsAnySelectedEnchantmentAtOrAboveMinimumOncePerBook() {
        assertEquals(4, AhoyBookGoals.countMatches(BOOKS, Set.of("unbreaking", "lure"), 2));
    }

    @Test
    void changingTargetsOrLevelRecountsPreviouslyObservedBooks() {
        assertEquals(2, AhoyBookGoals.countMatches(BOOKS, Set.of("mending"), 1));
        assertEquals(4, AhoyBookGoals.countMatches(BOOKS, Set.of("unbreaking"), 2));
        assertEquals(1, AhoyBookGoals.countMatches(BOOKS, Set.of("unbreaking"), 3));
        assertEquals(0, AhoyBookGoals.countMatches(BOOKS, Set.of("mending"), 2));
    }
}
