package com.niixlabs.netlanes.protocol.payload;

import com.niixlabs.netlanes.bridge.ConnectionBridge;
import com.niixlabs.netlanes.bridge.ConnectionBridgeHolder;
import com.niixlabs.netlanes.config.ClientConfig;
import net.minecraft.network.Connection;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class NetLanesPayloads {

    private NetLanesPayloads() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("2").optional();
        registrar.playToClient(TunnelOfferPayload.TYPE, TunnelOfferPayload.STREAM_CODEC, NetLanesPayloads::handleOffer);
        registrar.playToClient(TunnelActivatePayload.TYPE, TunnelActivatePayload.STREAM_CODEC, NetLanesPayloads::handleActivate);
        registrar.playToServer(TunnelReadyPayload.TYPE, TunnelReadyPayload.STREAM_CODEC, NetLanesPayloads::handleReady);
    }

    private static void handleOffer(TunnelOfferPayload payload, IPayloadContext context) {
        if (!ClientConfig.ENABLED.get()) {
            return;
        }
        Connection connection = context.connection();
        ConnectionBridge bridge = ((ConnectionBridgeHolder) connection).netlanes$getOrCreateBridge();
        bridge.acceptServerOffer(payload);
    }

    private static void handleActivate(TunnelActivatePayload payload, IPayloadContext context) {
        Connection connection = context.connection();
        ConnectionBridge bridge = ((ConnectionBridgeHolder) connection).netlanes$getBridge();
        if (bridge != null) {
            bridge.onClientActivateProcessed(payload.activeLaneMask());
        }
    }

    private static void handleReady(TunnelReadyPayload payload, IPayloadContext context) {
    }
}