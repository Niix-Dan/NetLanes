package com.niixlabs.netlanes.protocol;

import io.netty.buffer.ByteBuf;

public record CausalHeader(
        int phaseEpoch,
        long requiredLane0Seq,
        long requiredWorldSeq,
        int namespaceHash,
        long namespaceSeq
) {
    public static final int BYTE_SIZE = 4 + 8 + 8 + 4 + 8;

    public boolean hasNamespaceOrder() {
        return namespaceHash != 0 && namespaceSeq >= 0;
    }

    public void write(ByteBuf out) {
        out.writeInt(phaseEpoch);
        out.writeLong(requiredLane0Seq);
        out.writeLong(requiredWorldSeq);
        out.writeInt(namespaceHash);
        out.writeLong(namespaceSeq);
    }

    public static CausalHeader read(ByteBuf in) {
        int phaseEpoch = in.readInt();
        long requiredLane0Seq = in.readLong();
        long requiredWorldSeq = in.readLong();
        int namespaceHash = in.readInt();
        long namespaceSeq = in.readLong();
        return new CausalHeader(phaseEpoch, requiredLane0Seq, requiredWorldSeq, namespaceHash, namespaceSeq);
    }
}