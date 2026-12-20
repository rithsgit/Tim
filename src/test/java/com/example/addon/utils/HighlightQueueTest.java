package com.example.addon.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class HighlightQueueTest {
    @Test
    void priorityAndTieBreakAreIndependentOfSubmissionOrder() {
        for (boolean reverse : List.of(false, true)) {
            HighlightQueue<String> queue = new HighlightQueue<>();
            List<String> rendered = new ArrayList<>();
            Runnable first = () -> queue.submit("chest", 2, "b", () -> rendered.add("b"));
            Runnable second = () -> queue.submit("chest", 2, "a", () -> rendered.add("a"));
            if (reverse) {
                second.run();
                first.run();
            } else {
                first.run();
                second.run();
            }
            queue.submit("chest", 1, "0", () -> rendered.add("lower"));
            queue.flush();
            assertEquals(List.of("a"), rendered);
        }
    }

    @Test
    void beamsAndHighlightsAreIndependentAndDoNotPersistAcrossFrames() {
        HighlightQueue<String> queue = new HighlightQueue<>();
        List<String> rendered = new ArrayList<>();
        queue.submit("box", 2, "loot", () -> rendered.add("loot box"));
        queue.submit("box", 0, "other", () -> rendered.add("other box"));
        queue.submit("beam", 0, "other", () -> rendered.add("other beam"));
        queue.after(() -> rendered.add("done"));
        queue.flush();
        queue.flush();
        assertEquals(List.of("loot box", "other beam", "done"), rendered);
        queue.submit("box", 0, "other", () -> rendered.add("fallback"));
        queue.flush();
        assertEquals(List.of("loot box", "other beam", "done", "fallback"), rendered);
    }
}
