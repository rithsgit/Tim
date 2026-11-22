package com.example.addon.modules.utility;

import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

final class AhoyInventoryMatcher {
    static final int WAITING = -1;
    static final int AMBIGUOUS = -2;

    private AhoyInventoryMatcher() {}

    static <T> int findIsolatedPickup(List<T> before, List<T> after, T item, int amount,
                                      Predicate<T> empty, BiPredicate<T, T> sameItem,
                                      ToIntFunction<T> count) {
        if (before.size() != after.size() || amount <= 0) return AMBIGUOUS;
        int candidate = WAITING;
        for (int i = 0; i < before.size(); i++) {
            T oldStack = before.get(i);
            T newStack = after.get(i);
            boolean unchanged = empty.test(oldStack) ? empty.test(newStack)
                : !empty.test(newStack) && sameItem.test(oldStack, newStack)
                    && count.applyAsInt(oldStack) == count.applyAsInt(newStack);
            if (unchanged) continue;
            if (candidate != WAITING || !empty.test(oldStack) || empty.test(newStack)
                || !sameItem.test(item, newStack) || count.applyAsInt(newStack) != amount) {
                return AMBIGUOUS;
            }
            candidate = i;
        }
        return candidate;
    }
}
