package com.example.addon.utils;

import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.network.packet.c2s.query.QueryPingC2SPacket;
import net.minecraft.network.packet.s2c.query.PingResultS2CPacket;

/**
 * Measures the real round-trip time to the server with the same ping packet vanilla uses for the F3 ping chart.
 * Vanilla only sends it while that chart is open, and the tab-list latency is updated rarely and is 0 on some servers,
 * so pings are only sent while something is asking for them via {@link #request()}.
 */
public final class PingTracker {
    public static final PingTracker INSTANCE = new PingTracker();

    private static final MinecraftClient mc = MinecraftClient.getInstance();
    private static final long SEND_INTERVAL_MS = 1000;
    private static final long REPLY_TIMEOUT_MS = 5000;
    private static final long ACTIVE_WINDOW_MS = 3000;
    private static final long SAMPLE_MAX_AGE_MS = 6000;
    private static final int SAMPLE_COUNT = 4;

    private final long[] samples = new long[SAMPLE_COUNT];
    private int sampleIndex;
    private int sampleSize;
    private volatile long lastSampleAtMs;
    private volatile long pendingStartMs;
    private volatile long lastRequestMs;
    private long lastSendMs;

    private PingTracker() {}

    private static long nowMs() {
        return System.nanoTime() / 1_000_000L;
    }

    /** Keeps pinging alive; call every frame/tick while ping is displayed. */
    public void request() {
        lastRequestMs = nowMs();
    }

    /** Smoothed ping in ms, falling back to the tab-list latency, or -1 when unknown. */
    public int getPing() {
        long age = nowMs() - lastSampleAtMs;
        synchronized (samples) {
            if (sampleSize > 0 && age <= SAMPLE_MAX_AGE_MS) {
                long sum = 0;
                for (int i = 0; i < sampleSize; i++) sum += samples[i];
                return (int) Math.round((double) sum / sampleSize);
            }
        }

        if (mc.player == null || mc.getNetworkHandler() == null) return -1;
        PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return entry != null && entry.getLatency() > 0 ? entry.getLatency() : -1;
    }

    private void reset() {
        pendingStartMs = 0;
        lastSampleAtMs = 0;
        synchronized (samples) {
            sampleIndex = 0;
            sampleSize = 0;
        }
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.getNetworkHandler() == null) {
            reset();
            return;
        }

        long now = nowMs();
        if (now - lastRequestMs > ACTIVE_WINDOW_MS) return;
        if (pendingStartMs != 0 && now - pendingStartMs < REPLY_TIMEOUT_MS) return;
        if (now - lastSendMs < SEND_INTERVAL_MS) return;

        lastSendMs = now;
        pendingStartMs = now;
        mc.getNetworkHandler().sendPacket(new QueryPingC2SPacket(now));
    }

    @EventHandler
    private void onPacketReceive(PacketEvent.Receive event) {
        if (!(event.packet instanceof PingResultS2CPacket packet)) return;

        long start = pendingStartMs;
        if (start == 0 || packet.startTime() != start) return;

        long now = nowMs();
        pendingStartMs = 0;
        lastSampleAtMs = now;
        synchronized (samples) {
            samples[sampleIndex] = Math.max(0, now - start);
            sampleIndex = (sampleIndex + 1) % SAMPLE_COUNT;
            if (sampleSize < SAMPLE_COUNT) sampleSize++;
        }
    }
}
