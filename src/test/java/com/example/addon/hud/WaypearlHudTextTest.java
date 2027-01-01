package com.example.addon.hud;

import java.util.List;
import java.util.function.ToDoubleFunction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WaypearlHudTextTest {
    @Test
    void reusesLineBreaksUntilMessageOrMetricsChange() {
        var layout = new WaypearlHudText();
        int[] calls = {0};
        ToDoubleFunction<String> measure = s -> { calls[0]++; return s.length(); };
        assertEquals(List.of("one", "two"), layout.layout("one two", 4, 1, 9, false, measure));
        int initial = calls[0];
        for (int i = 0; i < 100; i++) layout.layout("one two", 4, 1, 9, false, measure);
        assertEquals(initial, calls[0]);
        assertEquals(List.of("one two"), layout.layout("one two", 8, 1, 9, false, measure));
        assertEquals(List.of("one", "two"), layout.layout("one two", 8, 2, 18, false, s -> 2 * s.length()));
        assertEquals(List.of("next"), layout.layout("next", 8, 2, 18, false, s -> 2 * s.length()));
    }
}
