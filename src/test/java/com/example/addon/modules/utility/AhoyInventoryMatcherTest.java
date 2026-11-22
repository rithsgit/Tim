package com.example.addon.modules.utility;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AhoyInventoryMatcherTest {
    private record Stack(String item, int count) {}

    private static final Stack EMPTY = new Stack("", 0);
    private static final Stack COD = new Stack("cod", 1);
    private static final Stack OLD_COD = new Stack("cod", 8);

    private int match(List<Stack> before, List<Stack> after) {
        return AhoyInventoryMatcher.findIsolatedPickup(before, after, COD, 1,
            stack -> stack.count() == 0, (a, b) -> a.item().equals(b.item()), Stack::count);
    }

    @Test
    void acceptsOnlyAnIsolatedNewStack() {
        assertEquals(1, match(List.of(OLD_COD, EMPTY), List.of(OLD_COD, COD)));
        assertEquals(AhoyInventoryMatcher.WAITING, match(List.of(OLD_COD, EMPTY), List.of(OLD_COD, EMPTY)));
    }

    @Test
    void rejectsMergesAndUnrelatedInventoryChanges() {
        assertEquals(AhoyInventoryMatcher.AMBIGUOUS,
            match(List.of(OLD_COD, EMPTY), List.of(new Stack("cod", 9), EMPTY)));
        assertEquals(AhoyInventoryMatcher.AMBIGUOUS,
            match(List.of(OLD_COD, EMPTY), List.of(new Stack("cod", 7), COD)));
        assertEquals(AhoyInventoryMatcher.AMBIGUOUS,
            match(List.of(EMPTY, EMPTY), List.of(COD, COD)));
    }
}
