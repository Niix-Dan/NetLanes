package com.niixlabs.netlanes.metrics;

import java.util.concurrent.atomic.AtomicLong;

public final class LaneMetrics {
    private final AtomicLong packetsSent = new AtomicLong();
    private final AtomicLong packetsReceived = new AtomicLong();
    private final AtomicLong rawBytesSent = new AtomicLong();
    private final AtomicLong wireBytesSent = new AtomicLong();
    private final AtomicLong rawBytesReceived = new AtomicLong();
    private final AtomicLong wireBytesReceived = new AtomicLong();
    private final AtomicLong smoothedRttMicros = new AtomicLong(-1);
    private final AtomicLong jitterMicros = new AtomicLong(0);

    public void recordSentPacket() {
        packetsSent.incrementAndGet();
    }

    public void recordReceivedPacket() {
        packetsReceived.incrementAndGet();
    }

    public void recordOutboundCompression(int rawBytes, int wireBytes) {
        rawBytesSent.addAndGet(rawBytes);
        wireBytesSent.addAndGet(wireBytes);
    }

    public void recordInboundCompression(int rawBytes, int wireBytes) {
        rawBytesReceived.addAndGet(rawBytes);
        wireBytesReceived.addAndGet(wireBytes);
    }

    public void recordRttNanos(long rttNanos) {
        if (rttNanos <= 0 || rttNanos > 60_000_000_000L) {
            return;
        }
        long sampleMicros = rttNanos / 1_000L;
        long previous = smoothedRttMicros.get();
        if (previous < 0) {
            smoothedRttMicros.set(sampleMicros);
            return;
        }
        long diff = Math.abs(sampleMicros - previous);
        long nextRtt = (previous * 7L + sampleMicros) / 8L;
        long prevJitter = jitterMicros.get();
        long nextJitter = (prevJitter * 3L + diff) / 4L;
        smoothedRttMicros.set(nextRtt);
        jitterMicros.set(nextJitter);
    }

    public long packetsSent() {
        return packetsSent.get();
    }

    public long packetsReceived() {
        return packetsReceived.get();
    }

    public long rawBytesSent() {
        return rawBytesSent.get();
    }

    public long wireBytesSent() {
        return wireBytesSent.get();
    }

    public long rawBytesReceived() {
        return rawBytesReceived.get();
    }

    public long wireBytesReceived() {
        return wireBytesReceived.get();
    }

    public double rttMillis() {
        long micros = smoothedRttMicros.get();
        return micros < 0 ? -1.0 : micros / 1000.0;
    }

    public double jitterMillis() {
        return jitterMicros.get() / 1000.0;
    }

    public double compressionSavingsPercent() {
        long totalRaw = rawBytesSent.get() + rawBytesReceived.get();
        long totalWire = wireBytesSent.get() + wireBytesReceived.get();
        if (totalRaw <= 0) {
            return 0.0;
        }
        double ratio = 1.0 - ((double) totalWire / (double) totalRaw);
        return Math.max(0.0, ratio * 100.0);
    }

    public void reset() {
        packetsSent.set(0);
        packetsReceived.set(0);
        rawBytesSent.set(0);
        wireBytesSent.set(0);
        rawBytesReceived.set(0);
        wireBytesReceived.set(0);
        smoothedRttMicros.set(-1);
        jitterMicros.set(0);
    }
}