package com.example.addon.modules.inventory;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShiftDragTest {
    @Test void skipsVanillaClickAndRepeatedVisits() {
        Object chest = new Object();
        var drag = new ShiftDrag<>(chest, 0);
        assertFalse(drag.visit(chest, 0));
        assertTrue(drag.visit(chest, 1));
        assertTrue(drag.visit(chest, 2));
        assertFalse(drag.visit(chest, 1));
    }

    @Test void crossingBoundaryCannotReverseTransfersUntilANewDrag() {
        Object player = new Object();
        Object chest = new Object();
        var deposit = new ShiftDrag<>(player, 54);
        assertFalse(deposit.visit(chest, 1));
        assertTrue(deposit.visit(player, 55));

        var withdraw = new ShiftDrag<>(chest, 0);
        assertTrue(withdraw.visit(chest, 1));
        assertFalse(withdraw.visit(player, 55));
    }
}
