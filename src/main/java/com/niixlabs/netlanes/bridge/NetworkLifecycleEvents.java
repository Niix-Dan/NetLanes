package com.niixlabs.netlanes.bridge;

import com.niixlabs.netlanes.mixin.ServerCommonPacketListenerAccessor;
import com.niixlabs.netlanes.protocol.payload.TunnelOfferPayload;
import com.niixlabs.netlanes.tunnel.TunnelSessionRegistry;
import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

public final class NetworkLifecycleEvents {
    private final TunnelSessionRegistry registry;

    public NetworkLifecycleEvents(TunnelSessionRegistry registry) {
        this.registry = registry;
    }

    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!player.connection.hasChannel(TunnelOfferPayload.TYPE)) {
            return;
        }
        Connection connection = ((ServerCommonPacketListenerAccessor) player.connection).netlanes$getConnection();
        ConnectionBridge bridge = ((ConnectionBridgeHolder) connection).netlanes$getOrCreateBridge();
        bridge.beginServerHandshake(registry);
    }

    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Connection connection = ((ServerCommonPacketListenerAccessor) player.connection).netlanes$getConnection();
        ConnectionBridge bridge = ((ConnectionBridgeHolder) connection).netlanes$getBridge();
        if (bridge != null) {
            bridge.close();
        }
    }

    @SubscribeEvent
    public void onServerStopping(ServerStoppingEvent event) {
        registry.clearAll();
    }
}