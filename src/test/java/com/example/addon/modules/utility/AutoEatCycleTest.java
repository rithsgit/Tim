package com.example.addon.modules.utility;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AutoEatCycleTest {
    @Test void hungerUsesMissingPointsEvenOnFirstTick() {
        assertTrue(AutoEatCycle.hungry(0, 20));
        assertTrue(AutoEatCycle.hungry(18, 2));
        assertFalse(AutoEatCycle.hungry(19, 2));
        assertFalse(AutoEatCycle.hungry(20, 1));
    }

    @Test void completedMealStopsEvenWithMoreOfTheSameFood() {
        var meal = new AutoEatCycle();
        meal.start(32, false);
        assertTrue(meal.keepUsing(true));
        meal.consumed();
        assertFalse(meal.keepUsing(true));
        assertFalse(meal.end(2));
        assertFalse(meal.ready());
        assertFalse(meal.ready());
        assertTrue(meal.ready());
    }

    @Test void interruptedFireMealCanRetryWithoutClaimingProtection() {
        var meal = new AutoEatCycle();
        meal.start(32, true);
        assertFalse(meal.keepUsing(false));
        assertFalse(meal.end(100));
        assertFalse(meal.ready());
        for (int i = 0; i < 19; i++) assertFalse(meal.ready());
        assertTrue(meal.ready());
        meal.start(32, true);
        meal.consumed();
        assertTrue(meal.end(0));
        assertTrue(meal.ready());
    }

    @Test void missingCompletionCannotHoldUseIndefinitely() {
        var meal = new AutoEatCycle();
        meal.start(32, true);
        for (int i = 0; i < 32; i++) assertTrue(meal.keepUsing(true));
        for (int i = 0; i < 100 && meal.keepUsing(true); i++) {}
        assertFalse(meal.keepUsing(true));
        assertFalse(meal.end(0));
    }
}
