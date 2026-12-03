package com.niixlabs.netlanes.tunnel;

import com.niixlabs.netlanes.protocol.CausalHeader;
import com.niixlabs.netlanes.protocol.ProtocolConstants;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToMessageDecoder;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.protocol.Packet;

import java.util.List;
import java.util.function.Supplier;

public final class AuxiliaryFrameDecoder extends MessageToMessageDecoder<ByteBuf> {
    private final Supplier<ProtocolInfo<?>> protocolSupplier;

    public AuxiliaryFrameDecoder(Supplier<ProtocolInfo<?>> protocolSupplier) {
        this.protocolSupplier = protocolSupplier;
    }

    @Override
    protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {
        if (!in.isReadable()) {
            return;
        }
        byte opcode = in.readByte();
        switch (opcode) {
            case ProtocolConstants.OPCODE_HEARTBEAT -> out.add(AuxiliaryFrame.heartbeatFrame());
            case ProtocolConstants.OPCODE_PING -> {
                if (in.readableBytes() >= 8) {
                    out.add(AuxiliaryFrame.pingFrame(in.readLong()));
                }
            }
            case ProtocolConstants.OPCODE_PONG -> {
                if (in.readableBytes() >= 8) {
                    out.add(AuxiliaryFrame.pongFrame(in.readLong()));
                }
            }
            case ProtocolConstants.OPCODE_PACKET -> {
                if (in.readableBytes() < CausalHeader.BYTE_SIZE) {
                    return;
                }
                CausalHeader header = CausalHeader.read(in);
                ProtocolInfo<?> protocolInfo = protocolSupplier.get();
                if (protocolInfo == null) {
                    return;
                }
                Packet<?> packet = (Packet<?>) protocolInfo.codec().decode(in);
                out.add(AuxiliaryFrame.packetFrame(header, packet, null, null));
            }
            default -> {
            }
        }
    }
}