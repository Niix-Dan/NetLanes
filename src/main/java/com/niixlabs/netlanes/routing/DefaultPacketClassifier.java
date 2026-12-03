package com.niixlabs.netlanes.routing;

import com.niixlabs.netlanes.NetLanes;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundChunkBatchFinishedPacket;
import net.minecraft.network.protocol.game.ClientboundChunkBatchStartPacket;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheCenterPacket;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheRadiusPacket;
import net.minecraft.network.protocol.game.ClientboundStartConfigurationPacket;
import net.minecraft.network.protocol.game.ServerboundChunkBatchReceivedPacket;
import net.minecraft.network.protocol.game.ServerboundConfigurationAcknowledgedPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;

public final class DefaultPacketClassifier implements PacketClassifier {

    @Override
    public boolean isControlPacket(Packet<?> packet) {
        String namespace = extractModNamespace(packet);
        return NetLanes.MOD_ID.equals(namespace)
                || packet instanceof ClientboundStartConfigurationPacket
                || packet instanceof ServerboundConfigurationAcknowledgedPacket;
    }

    @Override
    public boolean isPhaseTransition(Packet<?> packet) {
        return packet instanceof ClientboundLoginPacket
                || packet instanceof ClientboundRespawnPacket;
    }

    @Override
    public boolean isWorldPacket(Packet<?> packet) {
        return packet instanceof ClientboundChunkBatchStartPacket
                || packet instanceof ClientboundLevelChunkWithLightPacket
                || packet instanceof ClientboundChunkBatchFinishedPacket
                || packet instanceof ClientboundLightUpdatePacket
                || packet instanceof ClientboundForgetLevelChunkPacket
                || packet instanceof ClientboundSetChunkCacheCenterPacket
                || packet instanceof ClientboundSetChunkCacheRadiusPacket
                || packet instanceof ClientboundSectionBlocksUpdatePacket
                || packet instanceof ClientboundBlockEntityDataPacket
                || packet instanceof ServerboundChunkBatchReceivedPacket;
    }

    @Override
    public boolean isStructuralLane0(Packet<?> packet) {
        return packet instanceof ClientboundLoginPacket
                || packet instanceof ClientboundRespawnPacket
                || packet instanceof ClientboundAddEntityPacket
                || packet instanceof ClientboundRemoveEntitiesPacket
                || packet instanceof ClientboundOpenScreenPacket
                || packet instanceof ClientboundContainerClosePacket
                || packet instanceof ClientboundContainerSetContentPacket
                || packet instanceof ClientboundBlockUpdatePacket
                || packet instanceof ServerboundUseItemOnPacket
                || packet instanceof ServerboundPlayerActionPacket
                || packet instanceof ServerboundContainerClickPacket
                || packet instanceof ServerboundContainerClosePacket;
    }

    @Override
    public String extractModNamespace(Packet<?> packet) {
        if (packet instanceof ClientboundCustomPayloadPacket custom) {
            return custom.payload().type().id().getNamespace();
        }
        if (packet instanceof ServerboundCustomPayloadPacket custom) {
            return custom.payload().type().id().getNamespace();
        }
        return null;
    }
}