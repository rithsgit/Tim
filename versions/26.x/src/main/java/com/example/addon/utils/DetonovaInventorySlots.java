package com.example.addon.utils;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

public final class DetonovaInventorySlots {
    private DetonovaInventorySlots() {}

    public static <T> T find(List<T> slots, ToIntFunction<T> playerIndex, Predicate<T> canSwap) {
        T found = null;
        int lowest = 36;
        for (T slot : slots) {
            int index = playerIndex.applyAsInt(slot);
            if (index >= 9 && index < lowest && canSwap.test(slot)) {
                found = slot;
                lowest = index;
            }
        }
        return found;
    }
}
