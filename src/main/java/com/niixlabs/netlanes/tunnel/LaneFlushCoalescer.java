package com.niixlabs.netlanes.tunnel;

import com.niixlabs.netlanes.protocol.LaneType;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public final class LaneFlushCoalescer {
    private final Map<LaneType, CoalesceState> states = new EnumMap<>(LaneType.class);

    public LaneFlushCoalescer() {
        for (LaneType lane : LaneType.values()) {
            states.put(lane, new CoalesceState());
        }
    }

    public ChannelFuture write(
            LaneType lane,
            Channel channel,
            AuxiliaryFrame frame,
            boolean immediateFlush,
            int coalesceWindowMs,
            int coalesceMaxPackets
    ) {
        if (lane.isLowLatency() || coalesceWindowMs <= 0) {
            if (immediateFlush) {
                return channel.writeAndFlush(frame);
            }
            ChannelFuture future = channel.write(frame);
            CoalesceState state = states.get(lane);
            if (state.flushScheduled.compareAndSet(false, true)) {
                channel.eventLoop().execute(() -> {
                    state.flushScheduled.set(false);
                    if (channel.isActive()) {
                        channel.flush();
                    }
                });
            }
            return future;
        }

        CoalesceState state = states.get(lane);
        int count = state.pendingPackets.incrementAndGet();
        if (count >= coalesceMaxPackets) {
            state.pendingPackets.set(0);
            return channel.writeAndFlush(frame);
        }

        ChannelFuture future = channel.write(frame);
        if (state.flushScheduled.compareAndSet(false, true)) {
            channel.eventLoop().schedule(() -> {
                state.flushScheduled.set(false);
                if (state.pendingPackets.getAndSet(0) > 0 && channel.isActive()) {
                    channel.flush();
                }
            }, coalesceWindowMs, TimeUnit.MILLISECONDS);
        }
        return future;
    }

    public void reset(LaneType lane) {
        CoalesceState state = states.get(lane);
        state.pendingPackets.set(0);
        state.flushScheduled.set(false);
    }

    private static final class CoalesceState {
        private final AtomicInteger pendingPackets = new AtomicInteger(0);
        private final AtomicBoolean flushScheduled = new AtomicBoolean(false);
    }
}