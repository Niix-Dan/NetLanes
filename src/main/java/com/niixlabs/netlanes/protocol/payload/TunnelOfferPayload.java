package com.niixlabs.netlanes.protocol.payload;

import com.niixlabs.netlanes.NetLanes;
import com.niixlabs.netlanes.config.CompressionMode;
import com.niixlabs.netlanes.protocol.ProtocolConstants;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record TunnelOfferPayload(
        byte[] authToken,
        byte[] sessionKey,
        int maxFrameBytes,
        boolean worldLaneEnabled,
        boolean modInteractiveLaneEnabled,
        boolean modBulkLaneEnabled,
        CompressionMode compressionMode,
        int compressionThresholdBytes,
        int compressionLevel
) implements CustomPacketPayload {

    public static final Type<TunnelOfferPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(NetLanes.MOD_ID, "tunnel_offer")
    );

    public static final StreamCodec<FriendlyByteBuf, TunnelOfferPayload> STREAM_CODEC = StreamCodec.of(
            TunnelOfferPayload::write,
            TunnelOfferPayload::read
    );

    private static void write(FriendlyByteBuf buf, TunnelOfferPayload payload) {
        buf.writeByteArray(payload.authToken);
        buf.writeByteArray(payload.sessionKey);
        buf.writeVarInt(payload.maxFrameBytes);
        buf.writeBoolean(payload.worldLaneEnabled);
        buf.writeBoolean(payload.modInteractiveLaneEnabled);
        buf.writeBoolean(payload.modBulkLaneEnabled);
        buf.writeEnum(payload.compressionMode);
        buf.writeVarInt(payload.compressionThresholdBytes);
        buf.writeVarInt(payload.compressionLevel);
    }

    private static TunnelOfferPayload read(FriendlyByteBuf buf) {
        byte[] authToken = buf.readByteArray(ProtocolConstants.TOKEN_LENGTH);
        byte[] sessionKey = buf.readByteArray(ProtocolConstants.AES_KEY_LENGTH);
        int maxFrameBytes = buf.readVarInt();
        boolean worldLaneEnabled = buf.readBoolean();
        boolean modInteractiveLaneEnabled = buf.readBoolean();
        boolean modBulkLaneEnabled = buf.readBoolean();
        CompressionMode compressionMode = buf.readEnum(CompressionMode.class);
        int compressionThresholdBytes = buf.readVarInt();
        int compressionLevel = buf.readVarInt();
        return new TunnelOfferPayload(
                authToken,
                sessionKey,
                maxFrameBytes,
                worldLaneEnabled,
                modInteractiveLaneEnabled,
                modBulkLaneEnabled,
                compressionMode,
                compressionThresholdBytes,
                compressionLevel
        );
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}