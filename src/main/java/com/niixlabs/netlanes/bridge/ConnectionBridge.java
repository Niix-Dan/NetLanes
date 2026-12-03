package com.niixlabs.netlanes.bridge;

import com.niixlabs.netlanes.NetLanes;
import com.niixlabs.netlanes.config.ClientConfig;
import com.niixlabs.netlanes.config.CompressionMode;
import com.niixlabs.netlanes.config.RoutingPolicy;
import com.niixlabs.netlanes.config.ServerConfig;
import com.niixlabs.netlanes.metrics.NetworkMetrics;
import com.niixlabs.netlanes.mixin.ConnectionAccessor;
import com.niixlabs.netlanes.ordering.CausalClock;
import com.niixlabs.netlanes.ordering.CausalPacketDispatcher;
import com.niixlabs.netlanes.ordering.CausalReorderBuffer;
import com.niixlabs.netlanes.protocol.CausalHeader;
import com.niixlabs.netlanes.protocol.LaneType;
import com.niixlabs.netlanes.protocol.ProtocolConstants;
import com.niixlabs.netlanes.protocol.compression.CompressionCodecRegistry;
import com.niixlabs.netlanes.protocol.payload.TunnelActivatePayload;
import com.niixlabs.netlanes.protocol.payload.TunnelOfferPayload;
import com.niixlabs.netlanes.protocol.payload.TunnelReadyPayload;
import com.niixlabs.netlanes.routing.AutoDemotionRouter;
import com.niixlabs.netlanes.routing.DefaultPacketClassifier;
import com.niixlabs.netlanes.routing.NamespaceTrafficTracker;
import com.niixlabs.netlanes.routing.PacketClassifier;
import com.niixlabs.netlanes.routing.RoutingDecision;
import com.niixlabs.netlanes.tunnel.AuxiliaryFrame;
import com.niixlabs.netlanes.tunnel.ClientTunnelConnector;
import com.niixlabs.netlanes.tunnel.LaneFlushCoalescer;
import com.niixlabs.netlanes.tunnel.TunnelSession;
import com.niixlabs.netlanes.tunnel.TunnelSessionRegistry;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.socket.SocketChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public final class ConnectionBridge {
    private final Connection primaryConnection;
    private final PacketClassifier classifier = new DefaultPacketClassifier();
    private final NamespaceTrafficTracker trafficTracker = new NamespaceTrafficTracker();
    private final CausalClock causalClock = new CausalClock(classifier);
    private final NetworkMetrics metrics = new NetworkMetrics();
    private final LaneFlushCoalescer flushCoalescer = new LaneFlushCoalescer();
    private final Map<LaneType, Channel> auxChannels = new EnumMap<>(LaneType.class);

    private volatile ProtocolInfo<?> inboundProtocolInfo;
    private volatile ProtocolInfo<?> outboundProtocolInfo;
    private volatile RoutingPolicy activePolicy;
    private volatile AutoDemotionRouter router;
    private volatile CausalReorderBuffer reorderBuffer;
    private volatile TunnelSession serverSession;
    private volatile TunnelOfferPayload activeClientOffer;
    private volatile boolean outboundActive;

    public ConnectionBridge(Connection primaryConnection) {
        this.primaryConnection = primaryConnection;
    }

    public void onInboundProtocolChanged(ProtocolInfo<?> protocolInfo) {
        this.inboundProtocolInfo = protocolInfo;
        if (protocolInfo.id() != ConnectionProtocol.PLAY) {
            suspendTunnels();
        }
    }

    public void onOutboundProtocolChanged(ProtocolInfo<?> protocolInfo) {
        this.outboundProtocolInfo = protocolInfo;
        if (protocolInfo.id() != ConnectionProtocol.PLAY) {
            suspendTunnels();
        }
    }

    public ProtocolInfo<?> inboundProtocolInfo() {
        return inboundProtocolInfo;
    }

    public ProtocolInfo<?> outboundProtocolInfo() {
        return outboundProtocolInfo;
    }

    public NetworkMetrics metrics() {
        return metrics;
    }

    public NamespaceTrafficTracker trafficTracker() {
        return trafficTracker;
    }

    public boolean isMultiLaneActive() {
        return outboundActive && activeAuxLaneCount() > 0;
    }

    public boolean isLaneActive(LaneType lane) {
        if (lane == LaneType.CRITICAL) {
            return primaryConnection.isConnected();
        }
        return getActiveAuxChannel(lane) != null;
    }

    public synchronized int activeAuxLaneCount() {
        int count = 0;
        for (Channel channel : auxChannels.values()) {
            if (channel.isActive()) {
                count++;
            }
        }
        return count;
    }

    public String activeCompressionLabel() {
        RoutingPolicy policy = activePolicy;
        if (policy == null) {
            return "RAW";
        }
        return CompressionCodecRegistry.activeCodecLabel(policy.compressionMode());
    }

    public void reloadServerPolicy() {
        if (primaryConnection.getReceiving() != PacketFlow.SERVERBOUND) {
            return;
        }
        RoutingPolicy policy = ServerConfig.asPolicy();
        this.activePolicy = policy;
        this.router = new AutoDemotionRouter(classifier, policy, trafficTracker, NetLanes.pinOverrides());
    }

    public void beginServerHandshake(TunnelSessionRegistry registry) {
        Channel primaryChannel = primaryChannel();
        if (!(primaryChannel instanceof SocketChannel)) {
            return;
        }
        RoutingPolicy policy = ServerConfig.asPolicy();
        if (!policy.isEnabled()) {
            return;
        }

        int expectedAux = countEnabledAuxLanes(policy);
        if (expectedAux == 0) {
            return;
        }

        this.activePolicy = policy;
        this.router = new AutoDemotionRouter(classifier, policy, trafficTracker, NetLanes.pinOverrides());
        this.reorderBuffer = new CausalReorderBuffer(causalClock, metrics, policy.maxReorderHoldMs());

        byte[] token = registry.generateRandomBytes(ProtocolConstants.TOKEN_LENGTH);
        byte[] key = registry.generateRandomBytes(ProtocolConstants.AES_KEY_LENGTH);
        InetAddress expectedIp = extractRemoteIp();

        TunnelSession session = new TunnelSession(
                token,
                key,
                expectedIp,
                this,
                expectedAux,
                policy.maxFrameBytes(),
                policy.heartbeatIntervalSeconds(),
                policy.pingProbeIntervalSeconds(),
                policy.compressionMode(),
                policy.compressionThresholdBytes(),
                policy.compressionLevel()
        );
        this.serverSession = session;
        registry.register(session);

        TunnelOfferPayload offer = new TunnelOfferPayload(
                token,
                key,
                policy.maxFrameBytes(),
                policy.isWorldLaneEnabled(),
                policy.isModInteractiveLaneEnabled(),
                policy.isModBulkLaneEnabled(),
                policy.compressionMode(),
                policy.compressionThresholdBytes(),
                policy.compressionLevel()
        );
        primaryConnection.send(new ClientboundCustomPayloadPacket(offer));

        primaryChannel.eventLoop().schedule(() -> {
            if (!session.isClosed() && session.attachedCount() > 0 && session.tryClaimActivation()) {
                primaryConnection.send(new ClientboundCustomPayloadPacket(new TunnelActivatePayload(session.activeLaneMask())));
            }
        }, 2, TimeUnit.SECONDS);

        primaryChannel.eventLoop().schedule(() -> {
            if (!session.isClosed() && session.attachedCount() == 0) {
                registry.unregister(session);
            }
        }, ServerConfig.HANDSHAKE_TIMEOUT_SECONDS.get(), TimeUnit.SECONDS);
    }

    public void onServerLaneAuthenticated(TunnelSession session) {
        if (session.attachedCount() >= session.expectedAuxLanes() && session.tryClaimActivation()) {
            primaryConnection.send(new ClientboundCustomPayloadPacket(new TunnelActivatePayload(session.activeLaneMask())));
        }
    }

    public void acceptServerOffer(TunnelOfferPayload offer) {
        Channel primaryChannel = primaryChannel();
        if (!(primaryChannel instanceof SocketChannel)) {
            return;
        }
        if (!(primaryConnection.getRemoteAddress() instanceof InetSocketAddress remoteAddress)) {
            return;
        }

        RoutingPolicy policy = ClientConfig.asPolicy(
                offer.worldLaneEnabled(),
                offer.modInteractiveLaneEnabled(),
                offer.modBulkLaneEnabled(),
                offer.maxFrameBytes(),
                offer.compressionMode(),
                offer.compressionThresholdBytes(),
                offer.compressionLevel()
        );
        if (!policy.isEnabled()) {
            return;
        }

        this.activeClientOffer = offer;
        this.activePolicy = policy;
        this.router = new AutoDemotionRouter(classifier, policy, trafficTracker, null);
        this.reorderBuffer = new CausalReorderBuffer(causalClock, metrics, policy.maxReorderHoldMs());

        if (offer.worldLaneEnabled()) {
            connectClientLane(remoteAddress, LaneType.WORLD, offer);
        }
        if (offer.modInteractiveLaneEnabled()) {
            connectClientLane(remoteAddress, LaneType.MOD_INTERACTIVE, offer);
        }
        if (offer.modBulkLaneEnabled()) {
            connectClientLane(remoteAddress, LaneType.MOD_BULK, offer);
        }
    }

    private void connectClientLane(InetSocketAddress remoteAddress, LaneType lane, TunnelOfferPayload offer) {
        ClientTunnelConnector.connectLane(
                remoteAddress,
                this,
                lane,
                offer.authToken(),
                offer.sessionKey(),
                offer.maxFrameBytes(),
                offer.compressionMode(),
                offer.compressionThresholdBytes(),
                offer.compressionLevel()
        );
    }

    public void onClientActivateProcessed(int activeLaneMask) {
        primaryConnection.send(new ServerboundCustomPayloadPacket(new TunnelReadyPayload(activeLaneMask)));
    }

    public synchronized void attachAuxiliaryChannel(LaneType lane, Channel channel) {
        Channel previous = auxChannels.put(lane, channel);
        flushCoalescer.reset(lane);
        if (previous != null && previous != channel && previous.isOpen()) {
            previous.close();
        }
    }

    public void onLaneDisconnected(LaneType lane, Channel channel) {
        synchronized (this) {
            if (auxChannels.get(lane) == channel) {
                auxChannels.remove(lane);
            }
        }
        flushCoalescer.reset(lane);

        TunnelSession session = serverSession;
        if (session != null) {
            session.detach(lane, channel);
        }

        CausalReorderBuffer buffer = reorderBuffer;
        if (buffer != null) {
            List<CausalReorderBuffer.PendingEntry> released = buffer.releaseLaneGaps(lane);
            CausalPacketDispatcher.dispatchAll(primaryConnection, released);
        }

        maybeScheduleClientReconnect(lane);
    }

    public boolean handleOutbound(Packet<?> packet, PacketSendListener listener, boolean flush) {
        if (isActivateOutboundMarker(packet)) {
            causalClock.resetOutbound();
            outboundActive = true;
            return false;
        }

        if (!outboundActive || router == null || activePolicy == null) {
            metrics.lane(LaneType.CRITICAL).recordSentPacket();
            return false;
        }

        RoutingDecision decision = router.route(packet);
        LaneType targetLane = resolveAvailableLane(decision.lane());
        if (targetLane == LaneType.CRITICAL) {
            causalClock.onOutboundLane0(packet);
            metrics.lane(LaneType.CRITICAL).recordSentPacket();
            return false;
        }

        Channel auxChannel = getActiveAuxChannel(targetLane);
        if (auxChannel == null) {
            causalClock.onOutboundLane0(packet);
            metrics.lane(LaneType.CRITICAL).recordSentPacket();
            return false;
        }

        CausalHeader header = targetLane == LaneType.WORLD
                ? causalClock.nextWorldHeader()
                : causalClock.nextModHeader(decision.namespace(), decision.dependsOnWorld());

        AuxiliaryFrame frame = AuxiliaryFrame.packetFrame(header, packet, decision.namespace(), listener);
        metrics.lane(targetLane).recordSentPacket();

        ChannelFuture future = flushCoalescer.write(
                targetLane,
                auxChannel,
                frame,
                flush,
                activePolicy.bulkCoalesceWindowMs(),
                activePolicy.bulkCoalesceMaxPackets()
        );

        if (listener != null) {
            future.addListener(f -> {
                if (f.isSuccess()) {
                    listener.onSuccess();
                } else {
                    Packet<?> fallback = listener.onFailure();
                    if (fallback != null && primaryConnection.isConnected()) {
                        primaryConnection.send(fallback);
                    }
                }
            });
        }
        return true;
    }

    public void onInboundLane0Handled(Packet<?> packet) {
        metrics.lane(LaneType.CRITICAL).recordReceivedPacket();

        if (isActivateInboundMarker(packet)) {
            causalClock.resetInbound();
            CausalReorderBuffer buffer = reorderBuffer;
            if (buffer != null) {
                buffer.activateInbound();
                CausalPacketDispatcher.dispatchAll(primaryConnection, buffer.drainReady());
            }
            return;
        }

        CausalReorderBuffer buffer = reorderBuffer;
        if (buffer == null) {
            return;
        }

        causalClock.onInboundLane0(packet);
        List<CausalReorderBuffer.PendingEntry> ready = buffer.drainReady();
        CausalPacketDispatcher.dispatchAll(primaryConnection, ready);
    }

    public void onInboundAuxiliaryFrame(LaneType lane, CausalHeader header, Packet<?> packet) {
        metrics.lane(lane).recordReceivedPacket();
        CausalReorderBuffer buffer = reorderBuffer;
        if (buffer == null) {
            return;
        }
        List<CausalReorderBuffer.PendingEntry> ready = buffer.submit(lane, header, packet);
        CausalPacketDispatcher.dispatchAll(primaryConnection, ready);
    }

    public void recordEncodedNamespaceBytes(String namespace, int bytes) {
        AutoDemotionRouter currentRouter = router;
        if (currentRouter != null) {
            currentRouter.recordEncodedBytes(namespace, bytes);
        }
    }

    public void close() {
        suspendTunnels();
        activeClientOffer = null;
        trafficTracker.clear();
        metrics.reset();
    }

    private void suspendTunnels() {
        outboundActive = false;

        TunnelSession session = serverSession;
        if (session != null) {
            serverSession = null;
            NetLanes.sessionRegistry().unregister(session);
        }

        synchronized (this) {
            for (Channel channel : auxChannels.values()) {
                if (channel.isOpen()) {
                    channel.close();
                }
            }
            auxChannels.clear();
        }

        for (LaneType lane : LaneType.values()) {
            flushCoalescer.reset(lane);
        }

        CausalReorderBuffer buffer = reorderBuffer;
        if (buffer != null) {
            buffer.reset();
        }
    }

    private void maybeScheduleClientReconnect(LaneType lane) {
        if (primaryConnection.getReceiving() != PacketFlow.CLIENTBOUND) {
            return;
        }
        TunnelOfferPayload offer = activeClientOffer;
        if (offer == null || !primaryConnection.isConnected() || !ClientConfig.AUTO_RECONNECT_DROPPED_LANES.get()) {
            return;
        }
        Channel primaryChannel = primaryChannel();
        if (primaryChannel == null || !(primaryConnection.getRemoteAddress() instanceof InetSocketAddress remoteAddress)) {
            return;
        }
        primaryChannel.eventLoop().schedule(() -> {
            if (primaryConnection.isConnected() && activeClientOffer == offer && getActiveAuxChannel(lane) == null) {
                connectClientLane(remoteAddress, lane, offer);
            }
        }, 3, TimeUnit.SECONDS);
    }

    private boolean isActivateOutboundMarker(Packet<?> packet) {
        if (primaryConnection.getReceiving() == PacketFlow.SERVERBOUND) {
            return packet instanceof ClientboundCustomPayloadPacket custom
                    && custom.payload() instanceof TunnelActivatePayload;
        }
        return packet instanceof ServerboundCustomPayloadPacket custom
                && custom.payload() instanceof TunnelReadyPayload;
    }

    private boolean isActivateInboundMarker(Packet<?> packet) {
        if (primaryConnection.getReceiving() == PacketFlow.CLIENTBOUND) {
            return packet instanceof ClientboundCustomPayloadPacket custom
                    && custom.payload() instanceof TunnelActivatePayload;
        }
        return packet instanceof ServerboundCustomPayloadPacket custom
                && custom.payload() instanceof TunnelReadyPayload;
    }

    private LaneType resolveAvailableLane(LaneType preferred) {
        if (preferred == LaneType.CRITICAL) {
            return LaneType.CRITICAL;
        }
        if (getActiveAuxChannel(preferred) != null) {
            return preferred;
        }
        if (preferred == LaneType.MOD_BULK && getActiveAuxChannel(LaneType.MOD_INTERACTIVE) != null) {
            return LaneType.MOD_INTERACTIVE;
        }
        if (preferred == LaneType.MOD_INTERACTIVE && getActiveAuxChannel(LaneType.MOD_BULK) != null) {
            return LaneType.MOD_BULK;
        }
        return LaneType.CRITICAL;
    }

    private synchronized Channel getActiveAuxChannel(LaneType lane) {
        Channel channel = auxChannels.get(lane);
        return (channel != null && channel.isActive()) ? channel : null;
    }

    private Channel primaryChannel() {
        return ((ConnectionAccessor) primaryConnection).netlanes$getChannel();
    }

    private InetAddress extractRemoteIp() {
        if (primaryConnection.getRemoteAddress() instanceof InetSocketAddress socketAddress) {
            return socketAddress.getAddress();
        }
        return null;
    }

    private static int countEnabledAuxLanes(RoutingPolicy policy) {
        int count = 0;
        if (policy.isWorldLaneEnabled()) {
            count++;
        }
        if (policy.isModInteractiveLaneEnabled()) {
            count++;
        }
        if (policy.isModBulkLaneEnabled()) {
            count++;
        }
        return count;
    }
}