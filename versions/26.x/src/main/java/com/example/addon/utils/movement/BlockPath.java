package com.example.addon.utils.movement;

import baritone.api.BaritoneAPI;
import baritone.api.pathing.goals.GoalBlock;
import net.minecraft.core.BlockPos;

public final class BlockPath {
    private BlockPath() {}

    public static void start(BlockPos target) {
        BaritoneAPI.getProvider().getPrimaryBaritone().getCustomGoalProcess().setGoalAndPath(new GoalBlock(target));
    }
}
