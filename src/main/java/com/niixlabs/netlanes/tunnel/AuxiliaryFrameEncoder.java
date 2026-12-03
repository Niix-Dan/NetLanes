package com.niixlabs.netlanes.tunnel;

import com.niixlabs.netlanes.protocol.ProtocolConstants;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToByteEncoder;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.protocol.Packet;

import java.util.function.BiConsumer;
import java.util.function.Supplier;

public final class AuxiliaryFrameEncoder extends MessageToByteEncoder<AuxiliaryFrame> {
    private final Supplier<ProtocolInfo<?>> protocolSupplier;
    private final BiConsumer<String, Integer> encodedBytesCallback;

    public AuxiliaryFrameEncoder(
            Supplier<ProtocolInfo<?>> protocolSupplier,
            BiConsumer<String, Integer> encodedBytesCallback
    ) {
        this.protocolSupplier = protocolSupplier;
        this.encodedBytesCallback = encodedBytesCallback;
    }

    @Override
    protected void encode(ChannelHandlerContext ctx, AuxiliaryFrame msg, ByteBuf out) {
        switch (msg.kind()) {
            case HEARTBEAT -> out.writeByte(ProtocolConstants.OPCODE_HEARTBEAT);
            case PING -> {
                out.writeByte(ProtocolConstants.OPCODE_PING);
                out.writeLong(msg.timestampNanos());
            }
            case PONG -> {
                out.writeByte(ProtocolConstants.OPCODE_PONG);
                out.writeLong(msg.timestampNanos());
            }
            case PACKET -> encodePacketFrame(msg, out);
        }
    }

    private void encodePacketFrame(AuxiliaryFrame msg, ByteBuf out) {
        ProtocolInfo<?> protocolInfo = protocolSupplier.get();
        if (protocolInfo == null) {
            throw new IllegalStateException("Outbound protocol unavailable");
        }
        out.writeByte(ProtocolConstants.OPCODE_PACKET);
        msg.header().write(out);
        int payloadStart = out.writerIndex();
        encodePacket(protocolInfo, out, msg.packet());
        int payloadBytes = out.writerIndex() - payloadStart;
        if (msg.namespace() != null) {
            encodedBytesCallback.accept(msg.namespace(), payloadBytes);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void encodePacket(ProtocolInfo protocolInfo, ByteBuf out, Packet<?> packet) {
        protocolInfo.codec().encode(out, packet);
    }
}