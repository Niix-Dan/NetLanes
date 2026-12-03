package com.niixlabs.netlanes.tunnel;

import com.niixlabs.netlanes.bridge.ConnectionBridge;
import com.niixlabs.netlanes.config.ClientConfig;
import com.niixlabs.netlanes.config.CompressionMode;
import com.niixlabs.netlanes.metrics.LaneMetrics;
import com.niixlabs.netlanes.protocol.LaneType;
import com.niixlabs.netlanes.protocol.ProtocolConstants;
import com.niixlabs.netlanes.protocol.compression.AdaptiveCompressionDecoder;
import com.niixlabs.netlanes.protocol.compression.AdaptiveCompressionEncoder;
import com.niixlabs.netlanes.protocol.compression.CompressionCodecRegistry;
import com.niixlabs.netlanes.protocol.compression.FrameCompressor;
import com.niixlabs.netlanes.protocol.crypto.AesStreamDecoder;
import com.niixlabs.netlanes.protocol.crypto.AesStreamEncoder;
import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.WriteBufferWaterMark;
import io.netty.channel.epoll.Epoll;
import io.netty.channel.epoll.EpollEventLoopGroup;
import io.netty.channel.epoll.EpollSocketChannel;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.ByteToMessageDecoder;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.codec.LengthFieldPrepender;
import io.netty.handler.timeout.IdleStateHandler;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class ClientTunnelConnector {
    private static final boolean USE_EPOLL = Epoll.isAvailable();
    private static final EventLoopGroup WORKER_GROUP = USE_EPOLL
            ? new EpollEventLoopGroup(2, new DaemonThreadFactory())
            : new NioEventLoopGroup(2, new DaemonThreadFactory());

    private ClientTunnelConnector() {
    }

    public static void connectLane(
            InetSocketAddress remoteAddress,
            ConnectionBridge bridge,
            LaneType lane,
            byte[] authToken,
            byte[] sessionKey,
            int maxFrameBytes,
            CompressionMode compressionMode,
            int compressionThreshold,
            int compressionLevel
    ) {
        boolean tcpNoDelay = lane.isLowLatency() || ClientConfig.TCP_NO_DELAY_ON_BULK_LANES.get();
        int connectTimeoutMs = ClientConfig.CONNECT_TIMEOUT_MS.get();
        int heartbeatSeconds = ClientConfig.HEARTBEAT_INTERVAL_SECONDS.get();
        int pingProbeSeconds = ClientConfig.PING_PROBE_INTERVAL_SECONDS.get();

        Bootstrap bootstrap = new Bootstrap()
                .group(WORKER_GROUP)
                .channel(USE_EPOLL ? EpollSocketChannel.class : NioSocketChannel.class)
                .option(ChannelOption.TCP_NODELAY, tcpNoDelay)
                .option(ChannelOption.SO_KEEPALIVE, true)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, connectTimeoutMs)
                .option(ChannelOption.WRITE_BUFFER_WATER_MARK, new WriteBufferWaterMark(lane.lowWaterMark(), lane.highWaterMark()))
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ch.pipeline().addLast(
                                ProtocolConstants.CLIENT_HANDSHAKE_NAME,
                                new ClientHandshakeHandler(
                                        bridge,
                                        lane,
                                        authToken,
                                        sessionKey,
                                        maxFrameBytes,
                                        heartbeatSeconds,
                                        pingProbeSeconds,
                                        compressionMode,
                                        compressionThreshold,
                                        compressionLevel
                                )
                        );
                    }
                });

        bootstrap.connect(remoteAddress);
    }

    private static final class ClientHandshakeHandler extends ByteToMessageDecoder {
        private final ConnectionBridge bridge;
        private final LaneType lane;
        private final byte[] authToken;
        private final byte[] sessionKey;
        private final int maxFrameBytes;
        private final int heartbeatSeconds;
        private final int pingProbeSeconds;
        private final CompressionMode compressionMode;
        private final int compressionThreshold;
        private final int compressionLevel;

        private ClientHandshakeHandler(
                ConnectionBridge bridge,
                LaneType lane,
                byte[] authToken,
                byte[] sessionKey,
                int maxFrameBytes,
                int heartbeatSeconds,
                int pingProbeSeconds,
                CompressionMode compressionMode,
                int compressionThreshold,
                int compressionLevel
        ) {
            this.bridge = bridge;
            this.lane = lane;
            this.authToken = authToken;
            this.sessionKey = sessionKey;
            this.maxFrameBytes = maxFrameBytes;
            this.heartbeatSeconds = heartbeatSeconds;
            this.pingProbeSeconds = pingProbeSeconds;
            this.compressionMode = compressionMode;
            this.compressionThreshold = compressionThreshold;
            this.compressionLevel = compressionLevel;
        }

        @Override
        public void channelActive(ChannelHandlerContext ctx) throws Exception {
            ByteBuf handshake = ctx.alloc().buffer(ProtocolConstants.HANDSHAKE_PACKET_LENGTH);
            handshake.writeInt(ProtocolConstants.MAGIC_HEADER);
            handshake.writeByte(lane.id());
            handshake.writeBytes(authToken);
            ctx.writeAndFlush(handshake);
            super.channelActive(ctx);
        }

        @Override
        protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {
            if (!in.isReadable()) {
                return;
            }
            byte ack = in.readByte();
            if (ack != ProtocolConstants.ACK_OK) {
                ctx.close();
                return;
            }
            upgradePipeline(ctx);
        }

        private void upgradePipeline(ChannelHandlerContext ctx) {
            ChannelPipeline pipeline = ctx.pipeline();
            Channel channel = ctx.channel();
            LaneMetrics laneMetrics = bridge.metrics().lane(lane);
            FrameCompressor compressor = CompressionCodecRegistry.resolvePreferred(compressionMode);

            pipeline.addLast(ProtocolConstants.IDLE_HANDLER_NAME, new IdleStateHandler(heartbeatSeconds * 3L, heartbeatSeconds, 0, TimeUnit.SECONDS));
            pipeline.addLast(ProtocolConstants.AES_DECODER_NAME, new AesStreamDecoder(sessionKey, lane.id(), ProtocolConstants.DIRECTION_S2C));
            pipeline.addLast(ProtocolConstants.AES_ENCODER_NAME, new AesStreamEncoder(sessionKey, lane.id(), ProtocolConstants.DIRECTION_C2S));
            pipeline.addLast(ProtocolConstants.FRAME_DECODER_NAME, new LengthFieldBasedFrameDecoder(maxFrameBytes + 64, 0, 4, 0, 4));
            pipeline.addLast(ProtocolConstants.FRAME_ENCODER_NAME, new LengthFieldPrepender(4));
            pipeline.addLast(ProtocolConstants.COMPRESSION_DECODER_NAME, new AdaptiveCompressionDecoder(maxFrameBytes, laneMetrics));
            pipeline.addLast(
                    ProtocolConstants.COMPRESSION_ENCODER_NAME,
                    new AdaptiveCompressionEncoder(compressor, compressionThreshold, compressionLevel, laneMetrics)
            );
            pipeline.addLast(ProtocolConstants.AUX_DECODER_NAME, new AuxiliaryFrameDecoder(bridge::inboundProtocolInfo));
            pipeline.addLast(
                    ProtocolConstants.AUX_ENCODER_NAME,
                    new AuxiliaryFrameEncoder(bridge::outboundProtocolInfo, bridge::recordEncodedNamespaceBytes)
            );
            pipeline.addLast(
                    ProtocolConstants.AUX_HANDLER_NAME,
                    new AuxiliaryChannelHandler(bridge, lane, pingProbeSeconds)
            );

            bridge.attachAuxiliaryChannel(lane, channel);
            pipeline.remove(this);
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            ctx.close();
        }
    }

    private static final class DaemonThreadFactory implements ThreadFactory {
        private final AtomicInteger counter = new AtomicInteger(1);

        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, "NetLanes-Client-IO-" + counter.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        }
    }
}