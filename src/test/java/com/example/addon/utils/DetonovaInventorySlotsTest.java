package com.example.addon.utils;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class DetonovaInventorySlotsTest {
    private record Slot(boolean player, int inventoryIndex, int screenId, boolean canSwap) {}

    private Slot find(List<Slot> slots) {
        return DetonovaInventorySlots.find(slots,
            slot -> slot.player() ? slot.inventoryIndex() : -1, Slot::canSwap);
    }

    @Test
    void selectsPlayerInventorySlotByInventoryIndexNotContainerSlotId() {
        Slot match = new Slot(true, 12, 57, true);
        assertEquals(match, find(List.of(
            new Slot(false, 9, 0, true),
            new Slot(true, 4, 58, true),
            new Slot(true, 20, 45, true),
            new Slot(true, 9, 54, false),
            match
        )));
    }

    @Test
    void refusesMissingBlockedOrNonInventorySlots() {
        assertNull(find(List.of(
            new Slot(false, 9, 0, true),
            new Slot(true, 9, 9, false),
            new Slot(true, 36, 5, true)
        )));
    }
}
