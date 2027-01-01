package com.example.addon.utils.movement;

import java.util.List;
import net.minecraft.core.BlockPos;

public interface SurfaceRoute {
    enum Result { None, Arrived, Failed, Cancelled, Interrupted }

    boolean isBaritoneIdle();
    boolean isActive();
    void start(List<BlockPos> destinations, boolean allowBreak, boolean allowPlace);
    void stop(String message);
    void interrupt(String message);
    List<BlockPos> remainingDestinations();
    Result result();
    BlockPos arrivedAt();
    String failureSummary();
}
