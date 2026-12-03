package com.niixlabs.netlanes.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.niixlabs.netlanes.NetLanes;
import com.niixlabs.netlanes.bridge.ConnectionBridge;
import com.niixlabs.netlanes.bridge.ConnectionBridgeHolder;
import com.niixlabs.netlanes.metrics.LaneMetrics;
import com.niixlabs.netlanes.metrics.NetworkMetrics;
import com.niixlabs.netlanes.mixin.ServerCommonPacketListenerAccessor;
import com.niixlabs.netlanes.protocol.LaneType;
import com.niixlabs.netlanes.routing.NamespaceTrafficTracker;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.List;
import java.util.Locale;

public final class NetLanesCommands {

    private NetLanesCommands() {
    }

    public static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("netlanes")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("status")
                        .executes(ctx -> showStatus(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> showStatus(ctx.getSource(), EntityArgument.getPlayer(ctx, "player")))))
                .then(Commands.literal("top")
                        .executes(ctx -> showTop(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> showTop(ctx.getSource(), EntityArgument.getPlayer(ctx, "player")))))
                .then(Commands.literal("pin")
                        .then(Commands.argument("namespace", StringArgumentType.word())
                                .then(Commands.argument("lane", StringArgumentType.word())
                                        .executes(ctx -> pinNamespace(
                                                ctx.getSource(),
                                                StringArgumentType.getString(ctx, "namespace"),
                                                StringArgumentType.getString(ctx, "lane")
                                        )))))
                .then(Commands.literal("reload")
                        .executes(ctx -> reloadAll(ctx.getSource())))
        );
    }

    private static int showStatus(CommandSourceStack source, ServerPlayer player) {
        ConnectionBridge bridge = bridgeOf(player);
        if (bridge == null) {
            source.sendFailure(Component.literal("NetLanes bridge unavailable for " + player.getScoreboardName()));
            return 0;
        }

        NetworkMetrics metrics = bridge.metrics();
        source.sendSuccess(() -> Component.literal(String.format(
                Locale.ROOT,
                "[NetLanes] %s | Active: %s (%d/3 aux) | Codec: %s | Saved: %.1f%% | Reorder Q: %d (peak %d, forced %d)",
                player.getScoreboardName(),
                bridge.isMultiLaneActive() ? "ON" : "FALLBACK",
                bridge.activeAuxLaneCount(),
                bridge.activeCompressionLabel(),
                metrics.totalSavingsPercent(),
                metrics.currentReorderDepth(),
                metrics.peakReorderDepth(),
                metrics.forcedReorderReleases()
        )).withStyle(ChatFormatting.AQUA), false);

        for (LaneType lane : LaneType.values()) {
            LaneMetrics lm = metrics.lane(lane);
            boolean active = bridge.isLaneActive(lane);
            String rttText = lane == LaneType.CRITICAL
                    ? player.connection.latency() + "ms"
                    : (lm.rttMillis() >= 0 ? String.format(Locale.ROOT, "%.1fms +/-%.1f", lm.rttMillis(), lm.jitterMillis()) : "n/a");
            String line = String.format(
                    Locale.ROOT,
                    "  %-4s [%s] RTT=%s | TX=%d pkts (%.1fKB->%.1fKB) | RX=%d pkts (%.1fKB->%.1fKB)",
                    lane.shortLabel(),
                    active ? "UP" : "DOWN",
                    rttText,
                    lm.packetsSent(),
                    lm.rawBytesSent() / 1024.0,
                    lm.wireBytesSent() / 1024.0,
                    lm.packetsReceived(),
                    lm.rawBytesReceived() / 1024.0,
                    lm.wireBytesReceived() / 1024.0
            );
            ChatFormatting color = active ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY;
            source.sendSuccess(() -> Component.literal(line).withStyle(color), false);
        }
        return 1;
    }

    private static int showTop(CommandSourceStack source, ServerPlayer player) {
        ConnectionBridge bridge = bridgeOf(player);
        if (bridge == null) {
            source.sendFailure(Component.literal("NetLanes bridge unavailable for " + player.getScoreboardName()));
            return 0;
        }

        List<NamespaceTrafficTracker.NamespaceSnapshot> top = bridge.trafficTracker().topSnapshots(10);
        if (top.isEmpty()) {
            source.sendSuccess(() -> Component.literal("[NetLanes] No mod CustomPayload traffic recorded yet.").withStyle(ChatFormatting.GRAY), false);
            return 1;
        }

        source.sendSuccess(() -> Component.literal("[NetLanes] Top mod namespaces for " + player.getScoreboardName()).withStyle(ChatFormatting.AQUA), false);
        for (NamespaceTrafficTracker.NamespaceSnapshot snap : top) {
            String line = String.format(
                    Locale.ROOT,
                    "  %-20s %-4s | %6.1f KB/s | %4d pkt/s | total %.1f KB | demotions=%d%s",
                    snap.namespace(),
                    snap.lastLane().shortLabel(),
                    snap.bytesPerSecond() / 1024.0,
                    snap.packetsPerSecond(),
                    snap.totalBytes() / 1024.0,
                    snap.demotionCount(),
                    snap.demoted() ? " [DEMOTED]" : ""
            );
            ChatFormatting color = snap.demoted() ? ChatFormatting.YELLOW : ChatFormatting.WHITE;
            source.sendSuccess(() -> Component.literal(line).withStyle(color), false);
        }
        return 1;
    }

    private static int pinNamespace(CommandSourceStack source, String namespace, String laneArg) {
        String normalized = laneArg.toLowerCase(Locale.ROOT);
        if (normalized.equals("auto")) {
            NetLanes.pinOverrides().unpin(namespace);
            source.sendSuccess(() -> Component.literal("[NetLanes] Unpinned " + namespace + " (back to Auto-Demotion).").withStyle(ChatFormatting.GREEN), true);
            return 1;
        }

        LaneType target = switch (normalized) {
            case "critical", "crit", "0" -> LaneType.CRITICAL;
            case "world", "wrld", "1" -> LaneType.WORLD;
            case "interactive", "mod", "2" -> LaneType.MOD_INTERACTIVE;
            case "bulk", "3" -> LaneType.MOD_BULK;
            default -> null;
        };

        if (target == null) {
            source.sendFailure(Component.literal("Invalid lane. Use: critical, interactive, bulk, world, or auto."));
            return 0;
        }

        NetLanes.pinOverrides().pin(namespace, target);
        source.sendSuccess(() -> Component.literal("[NetLanes] Pinned " + namespace + " -> " + target.name()).withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int reloadAll(CommandSourceStack source) {
        int count = 0;
        for (ServerPlayer player : source.getServer().getPlayerList().getPlayers()) {
            ConnectionBridge bridge = bridgeOf(player);
            if (bridge != null) {
                bridge.reloadServerPolicy();
                count++;
            }
        }
        int reloaded = count;
        source.sendSuccess(() -> Component.literal("[NetLanes] Reloaded routing policy for " + reloaded + " players.").withStyle(ChatFormatting.GREEN), true);
        return reloaded;
    }

    private static ConnectionBridge bridgeOf(ServerPlayer player) {
        Connection connection = ((ServerCommonPacketListenerAccessor) player.connection).netlanes$getConnection();
        return ((ConnectionBridgeHolder) connection).netlanes$getBridge();
    }
}