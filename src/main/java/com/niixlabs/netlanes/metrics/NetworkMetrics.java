package com.niixlabs.netlanes.metrics;

import com.niixlabs.netlanes.protocol.LaneType;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public final class NetworkMetrics {
    private final Map<LaneType, LaneMetrics> perLane = new EnumMap<>(LaneType.class);
    private final AtomicInteger currentReorderDepth = new AtomicInteger();
    private final AtomicInteger peakReorderDepth = new AtomicInteger();
    private final AtomicLong forcedReorderReleases = new AtomicLong();

    public NetworkMetrics() {
        for (LaneType lane : LaneType.values()) {
            perLane.put(lane, new LaneMetrics());
        }
    }

    public LaneMetrics lane(LaneType lane) {
        return perLane.get(lane);
    }

    public void updateReorderDepth(int depth) {
        currentReorderDepth.set(depth);
        peakReorderDepth.accumulateAndGet(depth, Math::max);
    }

    public void recordForcedReorderRelease() {
        forcedReorderReleases.incrementAndGet();
    }

    public int currentReorderDepth() {
        return currentReorderDepth.get();
    }

    public int peakReorderDepth() {
        return peakReorderDepth.get();
    }

    public long forcedReorderReleases() {
        return forcedReorderReleases.get();
    }

    public double totalSavingsPercent() {
        long raw = 0;
        long wire = 0;
        for (LaneMetrics metrics : perLane.values()) {
            raw += metrics.rawBytesSent() + metrics.rawBytesReceived();
            wire += metrics.wireBytesSent() + metrics.wireBytesReceived();
        }
        if (raw <= 0) {
            return 0.0;
        }
        double ratio = 1.0 - ((double) wire / (double) raw);
        return Math.max(0.0, ratio * 100.0);
    }

    public long totalRawBytes() {
        long total = 0;
        for (LaneMetrics metrics : perLane.values()) {
            total += metrics.rawBytesSent() + metrics.rawBytesReceived();
        }
        return total;
    }

    public long totalWireBytes() {
        long total = 0;
        for (LaneMetrics metrics : perLane.values()) {
            total += metrics.wireBytesSent() + metrics.wireBytesReceived();
        }
        return total;
    }

    public void reset() {
        for (LaneMetrics metrics : perLane.values()) {
            metrics.reset();
        }
        currentReorderDepth.set(0);
        peakReorderDepth.set(0);
        forcedReorderReleases.set(0);
    }
}