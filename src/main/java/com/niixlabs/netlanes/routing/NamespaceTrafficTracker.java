package com.niixlabs.netlanes.routing;

import com.niixlabs.netlanes.protocol.LaneType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public final class NamespaceTrafficTracker {
    private static final long WINDOW_NANOS = 1_000_000_000L;

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    public void recordPacket(String namespace) {
        Bucket bucket = buckets.computeIfAbsent(namespace, ignored -> new Bucket());
        bucket.rollIfNeeded(System.nanoTime());
        bucket.packetsInWindow.incrementAndGet();
        bucket.totalPackets.incrementAndGet();
    }

    public void recordBytes(String namespace, int bytes) {
        Bucket bucket = buckets.computeIfAbsent(namespace, ignored -> new Bucket());
        bucket.rollIfNeeded(System.nanoTime());
        bucket.bytesInWindow.addAndGet(bytes);
        bucket.totalBytes.addAndGet(bytes);
    }

    public void recordAssignedLane(String namespace, LaneType lane) {
        Bucket bucket = buckets.computeIfAbsent(namespace, ignored -> new Bucket());
        bucket.lastLane = lane;
    }

    public boolean isDemoted(String namespace, int maxBytesPerSec, int maxPacketsPerSec, int cooldownSeconds) {
        Bucket bucket = buckets.computeIfAbsent(namespace, ignored -> new Bucket());
        long now = System.nanoTime();
        bucket.rollIfNeeded(now);

        boolean exceedsNow = bucket.bytesInWindow.get() >= maxBytesPerSec
                || bucket.packetsInWindow.get() >= maxPacketsPerSec
                || bucket.lastCompletedBytes >= maxBytesPerSec
                || bucket.lastCompletedPackets >= maxPacketsPerSec;

        if (exceedsNow) {
            if (now >= bucket.demotedUntilNanos) {
                bucket.demotionCount.incrementAndGet();
            }
            bucket.demotedUntilNanos = now + cooldownSeconds * WINDOW_NANOS;
            return true;
        }
        return now < bucket.demotedUntilNanos;
    }

    public List<NamespaceSnapshot> topSnapshots(int limit) {
        long now = System.nanoTime();
        List<NamespaceSnapshot> result = new ArrayList<>(buckets.size());
        for (Map.Entry<String, Bucket> entry : buckets.entrySet()) {
            Bucket bucket = entry.getValue();
            bucket.rollIfNeeded(now);
            long bps = Math.max(bucket.bytesInWindow.get(), bucket.lastCompletedBytes);
            int pps = Math.max(bucket.packetsInWindow.get(), bucket.lastCompletedPackets);
            result.add(new NamespaceSnapshot(
                    entry.getKey(),
                    bucket.lastLane,
                    bps,
                    pps,
                    bucket.totalBytes.get(),
                    bucket.totalPackets.get(),
                    now < bucket.demotedUntilNanos,
                    bucket.demotionCount.get()
            ));
        }
        result.sort(Comparator.comparingLong(NamespaceSnapshot::totalBytes).reversed());
        return result.size() > limit ? result.subList(0, limit) : result;
    }

    public void clear() {
        buckets.clear();
    }

    public record NamespaceSnapshot(
            String namespace,
            LaneType lastLane,
            long bytesPerSecond,
            int packetsPerSecond,
            long totalBytes,
            long totalPackets,
            boolean demoted,
            int demotionCount
    ) {
    }

    private static final class Bucket {
        private final AtomicLong windowStartNanos = new AtomicLong(System.nanoTime());
        private final AtomicLong bytesInWindow = new AtomicLong(0);
        private final AtomicInteger packetsInWindow = new AtomicInteger(0);
        private final AtomicLong totalBytes = new AtomicLong(0);
        private final AtomicLong totalPackets = new AtomicLong(0);
        private final AtomicInteger demotionCount = new AtomicInteger(0);
        private volatile long lastCompletedBytes;
        private volatile int lastCompletedPackets;
        private volatile long demotedUntilNanos;
        private volatile LaneType lastLane = LaneType.MOD_INTERACTIVE;

        private void rollIfNeeded(long now) {
            long start = windowStartNanos.get();
            if (now - start >= WINDOW_NANOS && windowStartNanos.compareAndSet(start, now)) {
                lastCompletedBytes = bytesInWindow.getAndSet(0);
                lastCompletedPackets = packetsInWindow.getAndSet(0);
            }
        }
    }
}