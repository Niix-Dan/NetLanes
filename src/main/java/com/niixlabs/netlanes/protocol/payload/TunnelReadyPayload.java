package com.niixlabs.netlanes.protocol.payload;

import com.niixlabs.netlanes.NetLanes;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record TunnelReadyPayload(int readyLaneMask) implements CustomPacketPayload {

    public static final Type<TunnelReadyPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(NetLanes.MOD_ID, "tunnel_ready")
    );

    public static final StreamCodec<FriendlyByteBuf, TunnelReadyPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> buf.writeVarInt(payload.readyLaneMask),
            buf -> new TunnelReadyPayload(buf.readVarInt())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}