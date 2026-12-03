package com.niixlabs.netlanes.ordering;

import com.niixlabs.netlanes.mixin.ConnectionAccessor;
import io.netty.channel.Channel;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.RunningOnDifferentThreadException;

import java.util.List;
import java.util.concurrent.RejectedExecutionException;

public final class CausalPacketDispatcher {

    private CausalPacketDispatcher() {
    }

    public static void dispatchAll(Connection connection, List<CausalReorderBuffer.PendingEntry> entries) {
        if (entries.isEmpty() || !connection.isConnected()) {
            return;
        }
        Channel primaryChannel = ((ConnectionAccessor) connection).netlanes$getChannel();
        if (primaryChannel == null) {
            return;
        }
        if (primaryChannel.eventLoop().inEventLoop()) {
            dispatchImmediate(connection, entries);
        } else {
            primaryChannel.eventLoop().execute(() -> dispatchImmediate(connection, entries));
        }
    }

    private static void dispatchImmediate(Connection connection, List<CausalReorderBuffer.PendingEntry> entries) {
        if (!connection.isConnected()) {
            return;
        }
        PacketListener listener = connection.getPacketListener();
        if (listener == null || !listener.isAcceptingMessages()) {
            return;
        }
        for (CausalReorderBuffer.PendingEntry entry : entries) {
            if (!connection.isConnected() || !listener.isAcceptingMessages()) {
                return;
            }
            dispatchSingle(entry.packet(), listener);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends PacketListener> void dispatchSingle(Packet<?> packet, PacketListener listener) {
        if (!listener.shouldHandleMessage(packet)) {
            return;
        }
        try {
            ((Packet<T>) packet).handle((T) listener);
        } catch (RunningOnDifferentThreadException | RejectedExecutionException ignored) {
        }
    }
}