package com.niixlabs.netlanes.protocol.payload;

import com.niixlabs.netlanes.NetLanes;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record TunnelActivatePayload(int activeLaneMask) implements CustomPacketPayload {

    public static final Type<TunnelActivatePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(NetLanes.MOD_ID, "tunnel_activate")
    );

    public static final StreamCodec<FriendlyByteBuf, TunnelActivatePayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> buf.writeVarInt(payload.activeLaneMask),
            buf -> new TunnelActivatePayload(buf.readVarInt())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}