package com.niixlabs.netlanes.routing;

import net.minecraft.network.protocol.Packet;

public interface PacketClassifier {
    boolean isControlPacket(Packet<?> packet);

    boolean isPhaseTransition(Packet<?> packet);

    boolean isWorldPacket(Packet<?> packet);

    boolean isStructuralLane0(Packet<?> packet);

    String extractModNamespace(Packet<?> packet);
}