package com.niixlabs.netlanes.client;

import com.niixlabs.netlanes.bridge.ConnectionBridge;
import com.niixlabs.netlanes.bridge.ConnectionBridgeHolder;
import com.niixlabs.netlanes.config.ClientConfig;
import com.niixlabs.netlanes.metrics.LaneMetrics;
import com.niixlabs.netlanes.metrics.NetworkMetrics;
import com.niixlabs.netlanes.mixin.ClientCommonPacketListenerAccessor;
import com.niixlabs.netlanes.protocol.LaneType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.commands.Commands;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

import java.util.Locale;

public final class ClientCommands {

    private ClientCommands() {
    }

    public static void register(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("nlclient")
                .then(Commands.literal("hud")
                        .executes(ctx -> {
                            boolean next = !ClientConfig.HUD_ENABLED.get();
                            ClientConfig.HUD_ENABLED.set(next);
                            ClientConfig.SPEC.save();
                            ctx.getSource().sendSuccess(() -> Component.literal("[NetLanes] HUD " + (next ? "enabled" : "disabled")).withStyle(ChatFormatting.AQUA), true);
                            return 1;
                        }))
                .then(Commands.literal("status")
                        .executes(ctx -> {
                            ConnectionBridge bridge = currentBridge();
                            if (bridge == null) {
                                ctx.getSource().sendFailure(Component.literal("[NetLanes] Not connected to a NetLanes TCP server."));
                                return 0;
                            }
                            NetworkMetrics metrics = bridge.metrics();
                            ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                                    Locale.ROOT,
                                    "[NetLanes Client] %s (%d/3 aux) | Codec: %s | Saved: %.1f%% | Reorder Q: %d (peak %d, forced %d)",
                                    bridge.isMultiLaneActive() ? "ACTIVE" : "FALLBACK",
                                    bridge.activeAuxLaneCount(),
                                    bridge.activeCompressionLabel(),
                                    metrics.totalSavingsPercent(),
                                    metrics.currentReorderDepth(),
                                    metrics.peakReorderDepth(),
                                    metrics.forcedReorderReleases()
                            )).withStyle(ChatFormatting.AQUA), true);

                            int criticalLatency = currentPlayerLatencyMs();
                            for (LaneType lane : LaneType.values()) {
                                LaneMetrics lm = metrics.lane(lane);
                                boolean up = bridge.isLaneActive(lane);
                                String rtt;
                                if (lane == LaneType.CRITICAL) {
                                    rtt = criticalLatency >= 0 ? criticalLatency + "ms" : "-";
                                } else {
                                    rtt = lm.rttMillis() >= 0
                                            ? String.format(Locale.ROOT, "%.1fms", lm.rttMillis())
                                            : "-";
                                }
                                String line = String.format(
                                        Locale.ROOT,
                                        "  %-4s [%s] RTT=%s | Saved=%.1f%% | RX=%.1fKB",
                                        lane.shortLabel(),
                                        up ? "UP" : "DOWN",
                                        rtt,
                                        lm.compressionSavingsPercent(),
                                        lm.rawBytesReceived() / 1024.0
                                );
                                ctx.getSource().sendSuccess(() -> Component.literal(line).withStyle(up ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY), true);
                            }
                            return 1;
                        }))
        );
    }

    public static ConnectionBridge currentBridge() {
        ClientPacketListener listener = Minecraft.getInstance().getConnection();
        if (listener == null) {
            return null;
        }
        Connection connection = ((ClientCommonPacketListenerAccessor) listener).netlanes$getConnection();
        return ((ConnectionBridgeHolder) connection).netlanes$getBridge();
    }

    public static int currentPlayerLatencyMs() {
        Minecraft mc = Minecraft.getInstance();
        ClientPacketListener listener = mc.getConnection();
        if (listener == null || mc.player == null) {
            return -1;
        }
        PlayerInfo info = listener.getPlayerInfo(mc.player.getUUID());
        return info != null ? info.getLatency() : -1;
    }
}