package com.niixlabs.netlanes.ordering;

import com.niixlabs.netlanes.metrics.NetworkMetrics;
import com.niixlabs.netlanes.protocol.CausalHeader;
import com.niixlabs.netlanes.protocol.LaneType;
import net.minecraft.network.protocol.Packet;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

public final class CausalReorderBuffer {
    private static final int MAX_BUFFERED_PACKETS = 4096;
    private static final Comparator<PendingEntry> MOD_ORDER = Comparator.comparingLong(e -> e.header.namespaceSeq());

    private final ReentrantLock lock = new ReentrantLock(true);
    private final CausalClock clock;
    private final NetworkMetrics metrics;
    private final NamespaceSequencer namespaceSequencer = new NamespaceSequencer();
    private final Deque<PendingEntry> worldQueue = new ArrayDeque<>();
    private final Map<Integer, PriorityQueue<PendingEntry>> modQueues = new HashMap<>();
    private final AtomicInteger totalBuffered = new AtomicInteger(0);
    private final AtomicBoolean drainRequested = new AtomicBoolean(false);
    private final long maxHoldNanos;
    private volatile boolean inboundReady;

    public CausalReorderBuffer(CausalClock clock, NetworkMetrics metrics, int maxHoldMs) {
        this.clock = clock;
        this.metrics = metrics;
        this.maxHoldNanos = maxHoldMs * 1_000_000L;
    }

    public void activateInbound() {
        lock.lock();
        try {
            inboundReady = true;
            drainRequested.set(true);
        } finally {
            lock.unlock();
        }
    }

    public void reset() {
        lock.lock();
        try {
            inboundReady = false;
            drainRequested.set(false);
            worldQueue.clear();
            modQueues.clear();
            totalBuffered.set(0);
            namespaceSequencer.reset();
            metrics.updateReorderDepth(0);
        } finally {
            lock.unlock();
        }
    }

    public List<PendingEntry> submit(LaneType lane, CausalHeader header, Packet<?> packet) {
        long now = System.nanoTime();
        PendingEntry incoming = new PendingEntry(lane, header, packet, now);
        List<PendingEntry> ready;

        lock.lock();
        try {
            ready = lane == LaneType.WORLD
                    ? submitWorldLocked(incoming, now)
                    : submitModLocked(incoming, now);
        } finally {
            lock.unlock();
        }
        return retryPendingDrain(ready);
    }

    public List<PendingEntry> drainReady() {
        if (!inboundReady || totalBuffered.get() == 0) {
            return List.of();
        }
        drainRequested.set(true);
        if (!lock.tryLock()) {
            return List.of();
        }
        List<PendingEntry> ready = new ArrayList<>();
        try {
            drainLoopLocked(ready);
        } finally {
            lock.unlock();
        }
        return retryPendingDrain(ready);
    }

    public List<PendingEntry> releaseLaneGaps(LaneType droppedLane) {
        if (totalBuffered.get() == 0) {
            return List.of();
        }
        List<PendingEntry> released;
        lock.lock();
        try {
            if (totalBuffered.get() == 0) {
                return List.of();
            }
            released = new ArrayList<>();
            if (droppedLane == LaneType.WORLD) {
                while (!worldQueue.isEmpty()) {
                    PendingEntry entry = worldQueue.pollFirst();
                    totalBuffered.decrementAndGet();
                    consume(entry);
                    metrics.recordForcedReorderRelease();
                    released.add(entry);
                }
                Iterator<PriorityQueue<PendingEntry>> it = modQueues.values().iterator();
                while (it.hasNext()) {
                    PriorityQueue<PendingEntry> queue = it.next();
                    while (!queue.isEmpty() && queue.peek().header.requiredWorldSeq() > clock.inboundWorldSeq()) {
                        PendingEntry entry = queue.poll();
                        totalBuffered.decrementAndGet();
                        consume(entry);
                        metrics.recordForcedReorderRelease();
                        released.add(entry);
                    }
                    if (queue.isEmpty()) {
                        it.remove();
                    }
                }
            } else {
                Iterator<PriorityQueue<PendingEntry>> it = modQueues.values().iterator();
                while (it.hasNext()) {
                    PriorityQueue<PendingEntry> queue = it.next();
                    List<PendingEntry> remaining = new ArrayList<>();
                    while (!queue.isEmpty()) {
                        PendingEntry entry = queue.poll();
                        if (entry.lane == droppedLane) {
                            totalBuffered.decrementAndGet();
                            consume(entry);
                            metrics.recordForcedReorderRelease();
                            released.add(entry);
                        } else {
                            remaining.add(entry);
                        }
                    }
                    if (remaining.isEmpty()) {
                        it.remove();
                    } else {
                        queue.addAll(remaining);
                    }
                }
            }
            drainLoopLocked(released);
        } finally {
            lock.unlock();
        }
        return retryPendingDrain(released);
    }

    private List<PendingEntry> retryPendingDrain(List<PendingEntry> initial) {
        List<PendingEntry> result = initial;
        while (inboundReady && totalBuffered.get() > 0 && drainRequested.get() && lock.tryLock()) {
            try {
                List<PendingEntry> extra = new ArrayList<>();
                drainLoopLocked(extra);
                if (!extra.isEmpty()) {
                    if (result.isEmpty()) {
                        result = extra;
                    } else {
                        if (!(result instanceof ArrayList<PendingEntry>)) {
                            result = new ArrayList<>(result);
                        }
                        result.addAll(extra);
                    }
                }
            } finally {
                lock.unlock();
            }
        }
        return result;
    }

    private void drainLoopLocked(List<PendingEntry> out) {
        do {
            drainRequested.set(false);
            drainAllLocked(out, System.nanoTime());
        } while (drainRequested.get() && totalBuffered.get() > 0);
        metrics.updateReorderDepth(totalBuffered.get());
    }

    private List<PendingEntry> submitWorldLocked(PendingEntry incoming, long now) {
        if (inboundReady && worldQueue.isEmpty() && isWorldSatisfied(incoming.header)) {
            consume(incoming);
            if (modQueues.isEmpty()) {
                return List.of(incoming);
            }
            List<PendingEntry> ready = new ArrayList<>(4);
            ready.add(incoming);
            drainModsLocked(ready, now);
            metrics.updateReorderDepth(totalBuffered.get());
            return ready;
        }

        List<PendingEntry> ready = new ArrayList<>(4);
        evictIfFullLocked(ready);
        worldQueue.addLast(incoming);
        totalBuffered.incrementAndGet();
        if (inboundReady) {
            drainLoopLocked(ready);
        } else {
            metrics.updateReorderDepth(totalBuffered.get());
        }
        return ready;
    }

    private List<PendingEntry> submitModLocked(PendingEntry incoming, long now) {
        int key = incoming.header.namespaceHash();
        PriorityQueue<PendingEntry> queue = modQueues.get(key);
        if (inboundReady && (queue == null || queue.isEmpty()) && isModSatisfied(incoming.header)) {
            consume(incoming);
            return List.of(incoming);
        }

        List<PendingEntry> ready = new ArrayList<>(4);
        evictIfFullLocked(ready);
        modQueues.computeIfAbsent(key, ignored -> new PriorityQueue<>(8, MOD_ORDER)).add(incoming);
        totalBuffered.incrementAndGet();
        if (inboundReady) {
            drainLoopLocked(ready);
        } else {
            metrics.updateReorderDepth(totalBuffered.get());
        }
        return ready;
    }

    private void evictIfFullLocked(List<PendingEntry> out) {
        if (totalBuffered.get() < MAX_BUFFERED_PACKETS) {
            return;
        }
        if (!worldQueue.isEmpty()) {
            PendingEntry oldest = worldQueue.pollFirst();
            totalBuffered.decrementAndGet();
            consume(oldest);
            metrics.recordForcedReorderRelease();
            out.add(oldest);
            return;
        }
        Iterator<PriorityQueue<PendingEntry>> it = modQueues.values().iterator();
        if (it.hasNext()) {
            PriorityQueue<PendingEntry> queue = it.next();
            PendingEntry oldest = queue.poll();
            if (oldest != null) {
                totalBuffered.decrementAndGet();
                consume(oldest);
                metrics.recordForcedReorderRelease();
                out.add(oldest);
            }
            if (queue.isEmpty()) {
                it.remove();
            }
        }
    }

    private void drainAllLocked(List<PendingEntry> out, long now) {
        drainWorldLocked(out, now);
        if (!modQueues.isEmpty()) {
            drainModsLocked(out, now);
        }
    }

    private void drainWorldLocked(List<PendingEntry> out, long now) {
        while (!worldQueue.isEmpty()) {
            PendingEntry head = worldQueue.peekFirst();
            if (head.header.phaseEpoch() < clock.inboundPhaseEpoch()) {
                worldQueue.pollFirst();
                totalBuffered.decrementAndGet();
                continue;
            }
            boolean expired = (now - head.receivedAtNanos) >= maxHoldNanos;
            if (isWorldSatisfied(head.header) || expired) {
                worldQueue.pollFirst();
                totalBuffered.decrementAndGet();
                consume(head);
                if (expired) {
                    metrics.recordForcedReorderRelease();
                }
                out.add(head);
            } else {
                break;
            }
        }
    }

    private void drainModsLocked(List<PendingEntry> out, long now) {
        Iterator<PriorityQueue<PendingEntry>> it = modQueues.values().iterator();
        while (it.hasNext()) {
            PriorityQueue<PendingEntry> queue = it.next();
            while (!queue.isEmpty()) {
                PendingEntry head = queue.peek();
                if (head.header.phaseEpoch() < clock.inboundPhaseEpoch()) {
                    queue.poll();
                    totalBuffered.decrementAndGet();
                    if (head.header.hasNamespaceOrder()) {
                        namespaceSequencer.advancePast(head.header.namespaceHash(), head.header.namespaceSeq());
                    }
                    continue;
                }
                boolean expired = (now - head.receivedAtNanos) >= maxHoldNanos;
                if (isModSatisfied(head.header) || expired) {
                    queue.poll();
                    totalBuffered.decrementAndGet();
                    consume(head);
                    if (expired) {
                        metrics.recordForcedReorderRelease();
                    }
                    out.add(head);
                } else {
                    break;
                }
            }
            if (queue.isEmpty()) {
                it.remove();
            }
        }
    }

    private boolean isWorldSatisfied(CausalHeader header) {
        return header.phaseEpoch() == clock.inboundPhaseEpoch()
                && header.requiredLane0Seq() <= clock.inboundLane0Seq();
    }

    private boolean isModSatisfied(CausalHeader header) {
        if (header.phaseEpoch() != clock.inboundPhaseEpoch()) {
            return false;
        }
        if (header.requiredLane0Seq() > clock.inboundLane0Seq()) {
            return false;
        }
        if (header.requiredWorldSeq() > clock.inboundWorldSeq()) {
            return false;
        }
        if (header.hasNamespaceOrder()) {
            return namespaceSequencer.isNext(header.namespaceHash(), header.namespaceSeq());
        }
        return true;
    }

    private void consume(PendingEntry entry) {
        if (entry.lane == LaneType.WORLD) {
            clock.onInboundWorldDispatched();
        }
        if (entry.header.hasNamespaceOrder()) {
            namespaceSequencer.markConsumed(entry.header.namespaceHash(), entry.header.namespaceSeq());
        }
    }

    public record PendingEntry(
            LaneType lane,
            CausalHeader header,
            Packet<?> packet,
            long receivedAtNanos
    ) {
    }
}