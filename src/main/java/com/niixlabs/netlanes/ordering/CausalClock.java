package com.niixlabs.netlanes.ordering;

import com.niixlabs.netlanes.protocol.CausalHeader;
import com.niixlabs.netlanes.routing.PacketClassifier;
import net.minecraft.network.protocol.Packet;

import java.util.HashMap;
import java.util.Map;

public final class CausalClock {
    private final PacketClassifier classifier;
    private final Map<Integer, Long> outboundNamespaceSeq = new HashMap<>();

    private volatile int outboundPhaseEpoch;
    private volatile long outboundLane0Seq;
    private volatile long outboundWorldSeq;

    private volatile int inboundPhaseEpoch;
    private volatile long inboundLane0Seq;
    private volatile long inboundWorldSeq;

    public CausalClock(PacketClassifier classifier) {
        this.classifier = classifier;
    }

    public void resetOutbound() {
        outboundPhaseEpoch = 0;
        outboundLane0Seq = 0;
        outboundWorldSeq = 0;
        outboundNamespaceSeq.clear();
    }

    public void resetInbound() {
        inboundPhaseEpoch = 0;
        inboundLane0Seq = 0;
        inboundWorldSeq = 0;
    }

    public void onOutboundLane0(Packet<?> packet) {
        if (classifier.isPhaseTransition(packet)) {
            outboundPhaseEpoch++;
        }
        if (classifier.isStructuralLane0(packet) || classifier.isWorldPacket(packet)) {
            outboundLane0Seq++;
        }
    }

    public void onInboundLane0(Packet<?> packet) {
        if (classifier.isPhaseTransition(packet)) {
            inboundPhaseEpoch++;
        }
        if (classifier.isStructuralLane0(packet) || classifier.isWorldPacket(packet)) {
            inboundLane0Seq++;
        }
    }

    public CausalHeader nextWorldHeader() {
        outboundWorldSeq++;
        return new CausalHeader(outboundPhaseEpoch, outboundLane0Seq, 0L, 0, -1L);
    }

    public CausalHeader nextModHeader(String namespace, boolean dependsOnWorld) {
        int hash = stableHash(namespace);
        long seq = outboundNamespaceSeq.getOrDefault(hash, 0L);
        outboundNamespaceSeq.put(hash, seq + 1L);
        long worldDep = dependsOnWorld ? outboundWorldSeq : 0L;
        return new CausalHeader(outboundPhaseEpoch, outboundLane0Seq, worldDep, hash, seq);
    }

    public void onInboundWorldDispatched() {
        inboundWorldSeq++;
    }

    public int inboundPhaseEpoch() {
        return inboundPhaseEpoch;
    }

    public long inboundLane0Seq() {
        return inboundLane0Seq;
    }

    public long inboundWorldSeq() {
        return inboundWorldSeq;
    }

    public static int stableHash(String namespace) {
        int hash = 0x811C9DC5;
        for (int i = 0; i < namespace.length(); i++) {
            hash ^= namespace.charAt(i);
            hash *= 0x01000193;
        }
        return hash == 0 ? 1 : hash;
    }
}