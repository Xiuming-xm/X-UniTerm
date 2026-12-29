package com.xiuming.xuniterm.client;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;

public final class XutPerf {
    private static final boolean ENABLED = Boolean.getBoolean("xuniterm.perf");
    private static final Map<String, long[]> STATS = new LinkedHashMap<>();
    private static final Map<String, Long> PEAK = new LinkedHashMap<>();
    private static long nextDumpMs;
    private static int minFps = Integer.MAX_VALUE;

    private XutPerf() {}

    public static boolean enabled() { return ENABLED; }

    public static long start() { return ENABLED ? System.nanoTime() : 0L; }

    public static void end(String key, long startNanos) {
        if (!ENABLED) return;
        final long cost = System.nanoTime() - startNanos;
        synchronized (STATS) {
            final long[] s = STATS.computeIfAbsent(key, k -> new long[3]);
            s[0]++;
            s[1] += cost;
            if (cost > s[2]) s[2] = cost;
            final long prev = PEAK.getOrDefault(key, 0L);
            if (cost > prev) PEAK.put(key, cost);
        }
    }

    public static long peakMs(String key) {
        synchronized (STATS) {
            return PEAK.getOrDefault(key, 0L) / 1_000_000L;
        }
    }

    public static void reset() {
        synchronized (STATS) {
            STATS.clear();
            PEAK.clear();
            minFps = Integer.MAX_VALUE;
        }
    }

    public static void tick(Minecraft mc) {
        if (!ENABLED || mc == null) return;
        final long now = System.currentTimeMillis();
        final int fps = mc.getFps();
        synchronized (STATS) {
            if (fps > 0 && fps < minFps) minFps = fps;
        }
        if (now < nextDumpMs) return;
        nextDumpMs = now + 5000L;
        final StringBuilder sb = new StringBuilder("[XUT-PERF] fps=").append(fps)
                .append(" minFps=").append(minFps == Integer.MAX_VALUE ? -1 : minFps);
        minFps = Integer.MAX_VALUE;
        synchronized (STATS) {
            for (Map.Entry<String, long[]> e : STATS.entrySet()) {
                final long[] s = e.getValue();
                sb.append(' ').append(e.getKey()).append('=').append(s[0])
                        .append('/').append(s[1] / 1_000_000L).append("ms(max ")
                        .append(s[2] / 1_000_000L).append("ms)");
                s[0] = 0;
                s[1] = 0;
                s[2] = 0;
            }
        }
        System.out.println(sb);
    }
}
