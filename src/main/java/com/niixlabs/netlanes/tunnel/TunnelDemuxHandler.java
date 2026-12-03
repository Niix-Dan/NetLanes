package com.niixlabs.netlanes.tunnel;

import com.niixlabs.netlanes.NetLanes;
import com.niixlabs.netlanes.config.ServerConfig;
import com.niixlabs.netlanes.metrics.LaneMetrics;
import com.niixlabs.netlanes.mixin.ServerConnectionListenerAccessor;
import com.niixlabs.netlanes.protocol.LaneType;
import com.niixlabs.netlanes.protocol.ProtocolConstants;
import com.niixlabs.netlanes.protocol.compression.AdaptiveCompressionDecoder;
import com.niixlabs.netlanes.protocol.compression.AdaptiveCompressionEncoder;
import com.niixlabs.netlanes.protocol.compression.CompressionCodecRegistry;
import com.niixlabs.netlanes.protocol.compression.FrameCompressor;
import com.niixlabs.netlanes.protocol.crypto.AesStreamDecoder;
import com.niixlabs.netlanes.protocol.crypto.AesStreamEncoder;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOption;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.WriteBufferWaterMark;
import io.netty.handler.codec.ByteToMessageDecoder;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.codec.LengthFieldPrepender;
import io.netty.handler.timeout.IdleStateHandler;
import net.minecraft.network.Connection;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public final class TunnelDemuxHandler extends ByteToMessageDecoder {
    private final Connection dummyConnection;

    public TunnelDemuxHandler(Connection dummyConnection) {
        this.dummyConnection = dummyConnection;
    }

    @Override
    protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {
        int readable = in.readableBytes();
        if (readable < 1) {
            return;
        }

        int base = in.readerIndex();
        if (in.getByte(base) != ProtocolConstants.MAGIC_BYTE_0
                || (readable >= 2 && in.getByte(base + 1) != ProtocolConstants.MAGIC_BYTE_1)
                || (readable >= 3 && in.getByte(base + 2) != ProtocolConstants.MAGIC_BYTE_2)
                || (readable >= 4 && in.getByte(base + 3) != ProtocolConstants.MAGIC_BYTE_3)) {
            ctx.pipeline().remove(this);
            return;
        }

        if (readable < ProtocolConstants.HANDSHAKE_PACKET_LENGTH) {
            return;
        }

        in.skipBytes(4);
        byte laneId = in.readByte();
        byte[] token = new byte[ProtocolConstants.TOKEN_LENGTH];
        in.readBytes(token);

        LaneType lane = LaneType.fromId(laneId);
        TunnelSession session = NetLanes.sessionRegistry().find(token);

        if (lane == null || !lane.isAuxiliary() || session == null || session.isClosed() || !matchesRemoteAddress(ctx, session)) {
            reject(ctx);
            return;
        }

        if (!session.attach(lane, ctx.channel())) {
            reject(ctx);
            return;
        }

        detachDummyConnection();
        try {
            upgradePipeline(ctx, session, lane);
        } catch (Throwable throwable) {
            session.detach(lane, ctx.channel());
            ctx.close();
            return;
        }

        session.bridge().attachAuxiliaryChannel(lane, ctx.channel());
        session.bridge().onServerLaneAuthenticated(session);
    }

    private boolean matchesRemoteAddress(ChannelHandlerContext ctx, TunnelSession session) {
        if (!ServerConfig.STRICT_IP_MATCH.get()) {
            return true;
        }
        InetAddress expected = session.expectedAddress();
        if (expected == null) {
            return true;
        }
        if (ctx.channel().remoteAddress() instanceof InetSocketAddress remote) {
            return expected.equals(remote.getAddress());
        }
        return false;
    }

    private void detachDummyConnection() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null && server.getConnection() != null) {
            ((ServerConnectionListenerAccessor) server.getConnection()).netlanes$getConnections().remove(dummyConnection);
        }
    }

    private void upgradePipeline(ChannelHandlerContext ctx, TunnelSession session, LaneType lane) {
        ctx.channel().config().setOption(ChannelOption.TCP_NODELAY, lane.isLowLatency());
        ctx.channel().config().setOption(ChannelOption.SO_KEEPALIVE, true);
        ctx.channel().config().setWriteBufferWaterMark(new WriteBufferWaterMark(lane.lowWaterMark(), lane.highWaterMark()));

        ChannelPipeline pipeline = ctx.pipeline();
        for (String name : new ArrayList<>(pipeline.toMap().keySet())) {
            if (!name.equals(ProtocolConstants.DEMUX_HANDLER_NAME) && pipeline.get(name) != null) {
                pipeline.remove(name);
            }
        }

        ctx.writeAndFlush(Unpooled.wrappedBuffer(new byte[]{ProtocolConstants.ACK_OK}));

        byte[] key = session.sessionKey();
        int heartbeat = session.heartbeatIntervalSeconds();
        int maxFrame = session.maxFrameBytes();
        LaneMetrics laneMetrics = session.bridge().metrics().lane(lane);
        FrameCompressor compressor = CompressionCodecRegistry.resolvePreferred(session.compressionMode());

        pipeline.addLast(ProtocolConstants.IDLE_HANDLER_NAME, new IdleStateHandler(heartbeat * 3L, heartbeat, 0, TimeUnit.SECONDS));
        pipeline.addLast(ProtocolConstants.AES_DECODER_NAME, new AesStreamDecoder(key, lane.id(), ProtocolConstants.DIRECTION_C2S));
        pipeline.addLast(ProtocolConstants.AES_ENCODER_NAME, new AesStreamEncoder(key, lane.id(), ProtocolConstants.DIRECTION_S2C));
        pipeline.addLast(ProtocolConstants.FRAME_DECODER_NAME, new LengthFieldBasedFrameDecoder(maxFrame + 64, 0, 4, 0, 4));
        pipeline.addLast(ProtocolConstants.FRAME_ENCODER_NAME, new LengthFieldPrepender(4));
        pipeline.addLast(ProtocolConstants.COMPRESSION_DECODER_NAME, new AdaptiveCompressionDecoder(maxFrame, laneMetrics));
        pipeline.addLast(
                ProtocolConstants.COMPRESSION_ENCODER_NAME,
                new AdaptiveCompressionEncoder(
                        compressor,
                        session.compressionThresholdBytes(),
                        session.compressionLevel(),
                        laneMetrics
                )
        );
        pipeline.addLast(ProtocolConstants.AUX_DECODER_NAME, new AuxiliaryFrameDecoder(session.bridge()::inboundProtocolInfo));
        pipeline.addLast(
                ProtocolConstants.AUX_ENCODER_NAME,
                new AuxiliaryFrameEncoder(
                        session.bridge()::outboundProtocolInfo,
                        session.bridge()::recordEncodedNamespaceBytes
                )
        );
        pipeline.addLast(
                ProtocolConstants.AUX_HANDLER_NAME,
                new AuxiliaryChannelHandler(session.bridge(), lane, session.pingProbeIntervalSeconds())
        );

        pipeline.remove(this);
    }

    private void reject(ChannelHandlerContext ctx) {
        detachDummyConnection();
        ctx.writeAndFlush(Unpooled.wrappedBuffer(new byte[]{ProtocolConstants.ACK_REJECT}))
                .addListener(ignored -> ctx.close());
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        detachDummyConnection();
        ctx.close();
    }
}