package com.niixlabs.netlanes.tunnel;

import com.niixlabs.netlanes.protocol.CausalHeader;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;

public record AuxiliaryFrame(
        Kind kind,
        CausalHeader header,
        Packet<?> packet,
        String namespace,
        PacketSendListener sendListener,
        long timestampNanos
) {
    public enum Kind {
        HEARTBEAT,
        PACKET,
        PING,
        PONG
    }

    public static AuxiliaryFrame heartbeatFrame() {
        return new AuxiliaryFrame(Kind.HEARTBEAT, null, null, null, null, 0L);
    }

    public static AuxiliaryFrame pingFrame(long timestampNanos) {
        return new AuxiliaryFrame(Kind.PING, null, null, null, null, timestampNanos);
    }

    public static AuxiliaryFrame pongFrame(long timestampNanos) {
        return new AuxiliaryFrame(Kind.PONG, null, null, null, null, timestampNanos);
    }

    public static AuxiliaryFrame packetFrame(
            CausalHeader header,
            Packet<?> packet,
            String namespace,
            PacketSendListener sendListener
    ) {
        return new AuxiliaryFrame(Kind.PACKET, header, packet, namespace, sendListener, 0L);
    }
}