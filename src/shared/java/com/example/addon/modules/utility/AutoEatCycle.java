package com.example.addon.modules.utility;

final class AutoEatCycle {
    private int useTicks;
    private int delay;
    private boolean finished;
    private boolean fireMeal;

    static boolean hungry(int foodLevel, int hungerLoss) {
        return 20 - foodLevel >= hungerLoss;
    }

    void start(int duration, boolean forFire) {
        useTicks = duration + 20;
        fireMeal = forFire;
        finished = false;
    }

    boolean keepUsing(boolean usingTarget) {
        return !finished && usingTarget && useTicks-- > 0;
    }

    void consumed() {
        finished = true;
    }

    boolean end(int cooldown) {
        boolean protectedFromFire = finished && fireMeal;
        delay = finished ? cooldown : 20;
        finished = false;
        fireMeal = false;
        useTicks = 0;
        return protectedFromFire;
    }

    boolean ready() {
        if (delay == 0) return true;
        delay--;
        return false;
    }
}
