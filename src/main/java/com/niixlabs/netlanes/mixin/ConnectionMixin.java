package com.niixlabs.netlanes.mixin;

import com.niixlabs.netlanes.bridge.ConnectionBridge;
import com.niixlabs.netlanes.bridge.ConnectionBridgeHolder;
import com.niixlabs.netlanes.protocol.ProtocolConstants;
import com.niixlabs.netlanes.tunnel.TunnelDemuxHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.socket.SocketChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.PacketListener;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.protocol.Packet;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Connection.class)
public abstract class ConnectionMixin implements ConnectionBridgeHolder {

    @Shadow
    @Final
    private PacketFlow receiving;

    @Unique
    private ConnectionBridge netlanes$bridge;

    @Override
    public ConnectionBridge netlanes$getBridge() {
        return netlanes$bridge;
    }

    @Override
    public ConnectionBridge netlanes$getOrCreateBridge() {
        if (netlanes$bridge == null) {
            netlanes$bridge = new ConnectionBridge((Connection) (Object) this);
        }
        return netlanes$bridge;
    }

    @Inject(method = "channelActive", at = @At("TAIL"))
    private void netlanes$onChannelActive(ChannelHandlerContext context, CallbackInfo ci) {
        if (receiving == PacketFlow.SERVERBOUND && context.channel() instanceof SocketChannel) {
            if (context.pipeline().get(ProtocolConstants.DEMUX_HANDLER_NAME) == null) {
                context.pipeline().addFirst(
                        ProtocolConstants.DEMUX_HANDLER_NAME,
                        new TunnelDemuxHandler((Connection) (Object) this)
                );
            }
        }
    }

    @Inject(method = "setupInboundProtocol", at = @At("HEAD"))
    private <T extends PacketListener> void netlanes$onSetupInbound(
            ProtocolInfo<T> protocolInfo,
            T packetInfo,
            CallbackInfo ci
    ) {
        netlanes$getOrCreateBridge().onInboundProtocolChanged(protocolInfo);
    }

    @Inject(method = "setupOutboundProtocol", at = @At("HEAD"))
    private <T extends PacketListener> void netlanes$onSetupOutbound(
            ProtocolInfo<T> protocolInfo,
            CallbackInfo ci
    ) {
        netlanes$getOrCreateBridge().onOutboundProtocolChanged(protocolInfo);
    }

    @Inject(method = "doSendPacket", at = @At("HEAD"), cancellable = true)
    private void netlanes$onDoSendPacket(
            Packet<?> packet,
            @Nullable PacketSendListener sendListener,
            boolean flush,
            CallbackInfo ci
    ) {
        if (netlanes$bridge != null && netlanes$bridge.handleOutbound(packet, sendListener, flush)) {
            ci.cancel();
        }
    }

    @Inject(method = "channelRead0", at = @At("RETURN"))
    private void netlanes$onChannelRead0(ChannelHandlerContext context, Packet<?> packet, CallbackInfo ci) {
        if (netlanes$bridge != null) {
            netlanes$bridge.onInboundLane0Handled(packet);
        }
    }

    @Inject(method = "handleDisconnection", at = @At("HEAD"))
    private void netlanes$onHandleDisconnection(CallbackInfo ci) {
        if (netlanes$bridge != null) {
            netlanes$bridge.close();
        }
    }
}