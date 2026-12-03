package com.niixlabs.netlanes.tunnel;

import com.niixlabs.netlanes.bridge.ConnectionBridge;
import com.niixlabs.netlanes.config.CompressionMode;
import com.niixlabs.netlanes.protocol.LaneType;
import io.netty.channel.Channel;

import java.net.InetAddress;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

public final class TunnelSession {
    private final byte[] authToken;
    private final byte[] sessionKey;
    private final InetAddress expectedAddress;
    private final ConnectionBridge bridge;
    private final int expectedAuxLanes;
    private final int maxFrameBytes;
    private final int heartbeatIntervalSeconds;
    private final int pingProbeIntervalSeconds;
    private final CompressionMode compressionMode;
    private final int compressionThresholdBytes;
    private final int compressionLevel;
    private final Map<LaneType, Channel> channels = new EnumMap<>(LaneType.class);
    private final AtomicBoolean activationScheduled = new AtomicBoolean(false);
    private final AtomicBoolean closed = new AtomicBoolean(false);

    public TunnelSession(
            byte[] authToken,
            byte[] sessionKey,
            InetAddress expectedAddress,
            ConnectionBridge bridge,
            int expectedAuxLanes,
            int maxFrameBytes,
            int heartbeatIntervalSeconds,
            int pingProbeIntervalSeconds,
            CompressionMode compressionMode,
            int compressionThresholdBytes,
            int compressionLevel
    ) {
        this.authToken = Arrays.copyOf(authToken, authToken.length);
        this.sessionKey = Arrays.copyOf(sessionKey, sessionKey.length);
        this.expectedAddress = expectedAddress;
        this.bridge = bridge;
        this.expectedAuxLanes = expectedAuxLanes;
        this.maxFrameBytes = maxFrameBytes;
        this.heartbeatIntervalSeconds = heartbeatIntervalSeconds;
        this.pingProbeIntervalSeconds = pingProbeIntervalSeconds;
        this.compressionMode = compressionMode;
        this.compressionThresholdBytes = compressionThresholdBytes;
        this.compressionLevel = compressionLevel;
    }

    public byte[] authToken() {
        return Arrays.copyOf(authToken, authToken.length);
    }

    public byte[] sessionKey() {
        return Arrays.copyOf(sessionKey, sessionKey.length);
    }

    public InetAddress expectedAddress() {
        return expectedAddress;
    }

    public ConnectionBridge bridge() {
        return bridge;
    }

    public int maxFrameBytes() {
        return maxFrameBytes;
    }

    public int heartbeatIntervalSeconds() {
        return heartbeatIntervalSeconds;
    }

    public int pingProbeIntervalSeconds() {
        return pingProbeIntervalSeconds;
    }

    public CompressionMode compressionMode() {
        return compressionMode;
    }

    public int compressionThresholdBytes() {
        return compressionThresholdBytes;
    }

    public int compressionLevel() {
        return compressionLevel;
    }

    public boolean isClosed() {
        return closed.get();
    }

    public synchronized boolean attach(LaneType lane, Channel channel) {
        if (closed.get() || !lane.isAuxiliary()) {
            return false;
        }
        Channel existing = channels.get(lane);
        if (existing != null && existing.isActive()) {
            return false;
        }
        channels.put(lane, channel);
        return true;
    }

    public synchronized void detach(LaneType lane, Channel channel) {
        Channel current = channels.get(lane);
        if (current == channel) {
            channels.remove(lane);
        }
    }

    public synchronized int attachedCount() {
        int count = 0;
        for (Channel channel : channels.values()) {
            if (channel.isActive()) {
                count++;
            }
        }
        return count;
    }

    public synchronized int activeLaneMask() {
        int mask = 0;
        for (Map.Entry<LaneType, Channel> entry : channels.entrySet()) {
            if (entry.getValue().isActive()) {
                mask |= (1 << entry.getKey().id());
            }
        }
        return mask;
    }

    public int expectedAuxLanes() {
        return expectedAuxLanes;
    }

    public boolean tryClaimActivation() {
        return activationScheduled.compareAndSet(false, true);
    }

    public void closeAll() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        synchronized (this) {
            for (Channel channel : channels.values()) {
                if (channel.isOpen()) {
                    channel.close();
                }
            }
            channels.clear();
        }
    }
}