package com.example.addon.utils.movement;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PathCandidatesTest {
    @Test void failedRouteSkipsUnloadedAlternativesAndResumesAtCurrentGoal() {
        var route = new PathCandidates<Integer>();
        route.reset(List.of(3, 6, 10, 15));
        assertEquals(1, route.advance(distance -> distance != 6));
        assertEquals(10, route.current());

        var interrupted = route.remaining();
        route.reset(List.of());
        route.reset(interrupted);
        assertEquals(List.of(10, 15), route.remaining());
        assertEquals(0, route.advance(distance -> true));
        assertEquals(15, route.current());
    }

    @Test void noValidAlternativesExhaustsTheRoute() {
        var route = new PathCandidates<Integer>();
        route.reset(List.of(2, 3, 4));
        assertEquals(2, route.advance(distance -> false));
        assertTrue(route.remaining().isEmpty());
        route.reset(List.of(5));
        route.advance(distance -> true);
        assertTrue(route.remaining().isEmpty());
    }
}
