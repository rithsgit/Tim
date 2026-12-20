package com.example.addon.utils;

import meteordevelopment.meteorclient.events.game.GameLeftEvent;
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

    private final Samples samples = new Samples();
    private long pendingStartMs;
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
        int average = samples.average(nowMs());
        if (average >= 0) return average;

        if (mc.player == null || mc.getNetworkHandler() == null) return -1;
        PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return entry != null && entry.getLatency() > 0 ? entry.getLatency() : -1;
    }

    @EventHandler
    private void onGameLeft(GameLeftEvent event) {
        reset();
    }

    private synchronized void reset() {
        pendingStartMs = 0;
        lastRequestMs = 0;
        lastSendMs = 0;
        samples.clear();
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.getNetworkHandler() == null) {
            reset();
            return;
        }

        long now = nowMs();
        if (now - lastRequestMs > ACTIVE_WINDOW_MS) return;
        synchronized (this) {
            if (pendingStartMs != 0 && now - pendingStartMs < REPLY_TIMEOUT_MS) return;
            if (now - lastSendMs < SEND_INTERVAL_MS) return;
            lastSendMs = now;
            pendingStartMs = now;
        }
        mc.getNetworkHandler().sendPacket(new QueryPingC2SPacket(now));
    }

    @EventHandler
    private void onPacketReceive(PacketEvent.Receive event) {
        if (!(event.packet instanceof PingResultS2CPacket packet)) return;
        receive(packet.startTime());
    }

    private synchronized void receive(long start) {
        if (start == 0 || start != pendingStartMs) return;
        long now = nowMs();
        pendingStartMs = 0;
        if (now - start < REPLY_TIMEOUT_MS) samples.add(now, Math.max(0, now - start));
    }

    static final class Samples {
        private final long[] values = new long[SAMPLE_COUNT];
        private final long[] times = new long[SAMPLE_COUNT];
        private int next;
        private int size;

        synchronized void add(long now, long latency) {
            times[next] = now;
            values[next] = latency;
            next = (next + 1) % SAMPLE_COUNT;
            if (size < SAMPLE_COUNT) size++;
        }

        synchronized int average(long now) {
            long sum = 0;
            int count = 0;
            for (int i = 0; i < size; i++) {
                if (now - times[i] > SAMPLE_MAX_AGE_MS) continue;
                sum += values[i];
                count++;
            }
            return count == 0 ? -1 : (int) Math.round((double) sum / count);
        }

        synchronized void clear() {
            next = size = 0;
        }
    }
}
