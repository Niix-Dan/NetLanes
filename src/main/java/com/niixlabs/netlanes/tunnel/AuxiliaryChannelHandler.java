package com.niixlabs.netlanes.tunnel;

import com.niixlabs.netlanes.bridge.ConnectionBridge;
import com.niixlabs.netlanes.protocol.LaneType;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.timeout.IdleState;
import io.netty.handler.timeout.IdleStateEvent;
import io.netty.util.concurrent.ScheduledFuture;

import java.util.concurrent.TimeUnit;

public final class AuxiliaryChannelHandler extends SimpleChannelInboundHandler<AuxiliaryFrame> {
    private final ConnectionBridge bridge;
    private final LaneType lane;
    private final int pingProbeIntervalSeconds;
    private ScheduledFuture<?> pingTask;

    public AuxiliaryChannelHandler(ConnectionBridge bridge, LaneType lane, int pingProbeIntervalSeconds) {
        this.bridge = bridge;
        this.lane = lane;
        this.pingProbeIntervalSeconds = pingProbeIntervalSeconds;
    }

    @Override
    public void handlerAdded(ChannelHandlerContext ctx) {
        if (ctx.channel().isActive()) {
            startPingProbes(ctx);
        }
    }

    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        startPingProbes(ctx);
        super.channelActive(ctx);
    }

    private void startPingProbes(ChannelHandlerContext ctx) {
        if (pingTask != null || pingProbeIntervalSeconds <= 0) {
            return;
        }
        pingTask = ctx.executor().scheduleAtFixedRate(() -> {
            if (ctx.channel().isActive()) {
                ctx.writeAndFlush(AuxiliaryFrame.pingFrame(System.nanoTime()));
            }
        }, 1, pingProbeIntervalSeconds, TimeUnit.SECONDS);
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, AuxiliaryFrame frame) {
        switch (frame.kind()) {
            case HEARTBEAT -> {
            }
            case PING -> ctx.writeAndFlush(AuxiliaryFrame.pongFrame(frame.timestampNanos()));
            case PONG -> bridge.metrics().lane(lane).recordRttNanos(System.nanoTime() - frame.timestampNanos());
            case PACKET -> bridge.onInboundAuxiliaryFrame(lane, frame.header(), frame.packet());
        }
    }

    @Override
    public void userEventTriggered(ChannelHandlerContext ctx, Object evt) throws Exception {
        if (evt instanceof IdleStateEvent idle) {
            if (idle.state() == IdleState.WRITER_IDLE) {
                ctx.writeAndFlush(AuxiliaryFrame.heartbeatFrame());
            } else if (idle.state() == IdleState.READER_IDLE) {
                ctx.close();
            }
            return;
        }
        super.userEventTriggered(ctx, evt);
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        cancelPingTask();
        bridge.onLaneDisconnected(lane, ctx.channel());
        super.channelInactive(ctx);
    }

    @Override
    public void handlerRemoved(ChannelHandlerContext ctx) {
        cancelPingTask();
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        cancelPingTask();
        ctx.close();
    }

    private void cancelPingTask() {
        if (pingTask != null) {
            pingTask.cancel(false);
            pingTask = null;
        }
    }
}