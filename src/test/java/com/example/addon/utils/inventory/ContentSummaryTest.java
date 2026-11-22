package com.example.addon.utils.inventory;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ContentSummaryTest {
    private record Stack(String type, int amount, String variant) {}

    private static ContentSummary.Result<Stack> summarize(Stack... stacks) {
        return ContentSummary.summarize(List.of(stacks), s -> s.amount() > 0, Stack::type);
    }

    @Test
    void marksOnlyThreeOrMoreDifferentItemTypes() {
        Stack diamond = new Stack("diamond", 10, "plain");
        Stack namedDiamond = new Stack("diamond", 1, "named");
        Stack gold = new Stack("gold", 1, "plain");
        Stack iron = new Stack("iron", 1, "plain");
        assertNull(summarize().dominant());
        assertFalse(summarize().mixed());
        assertFalse(summarize(diamond, namedDiamond).mixed());
        assertFalse(summarize(diamond, namedDiamond, gold).mixed());
        assertFalse(summarize(diamond, gold, new Stack("iron", 0, "plain")).mixed());
        assertTrue(summarize(diamond, namedDiamond, gold, iron).mixed());
        assertFalse(summarize(diamond, gold).mixed());
    }

    @Test
    void preservesDominantSelectionBySlotsAndFirstEncounter() {
        Stack firstDiamond = new Stack("diamond", 1, "first");
        Stack secondDiamond = new Stack("diamond", 1, "second");
        Stack gold = new Stack("gold", 64, "plain");
        assertSame(firstDiamond, summarize(firstDiamond, gold).dominant());
        assertSame(firstDiamond, summarize(firstDiamond, gold, secondDiamond).dominant());
        assertSame(gold, summarize(gold, firstDiamond).dominant());
    }
}
