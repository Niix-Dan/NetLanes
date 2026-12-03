package com.niixlabs.netlanes.client;

import com.niixlabs.netlanes.NetLanes;
import com.niixlabs.netlanes.bridge.ConnectionBridge;
import com.niixlabs.netlanes.config.ClientConfig;
import com.niixlabs.netlanes.config.HudCorner;
import com.niixlabs.netlanes.metrics.LaneMetrics;
import com.niixlabs.netlanes.metrics.NetworkMetrics;
import com.niixlabs.netlanes.protocol.LaneType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class NetLanesHudOverlay implements LayeredDraw.Layer {

    public static void register(RegisterGuiLayersEvent event) {
        event.registerAboveAll(
                ResourceLocation.fromNamespaceAndPath(NetLanes.MOD_ID, "hud"),
                new NetLanesHudOverlay()
        );
    }

    @Override
    public void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        if (!ClientConfig.HUD_ENABLED.get()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.getDebugOverlay().showDebugScreen()) {
            return;
        }
        ConnectionBridge bridge = ClientCommands.currentBridge();
        if (bridge == null) {
            return;
        }

        NetworkMetrics metrics = bridge.metrics();
        int criticalLatency = ClientCommands.currentPlayerLatencyMs();
        List<HudLine> lines = new ArrayList<>(5);
        lines.add(new HudLine(
                String.format(
                        Locale.ROOT,
                        "NetLanes %s | %s -%.0f%%",
                        bridge.isMultiLaneActive() ? "ON" : "1-TCP",
                        bridge.activeCompressionLabel(),
                        metrics.totalSavingsPercent()
                ),
                bridge.isMultiLaneActive() ? 0x55FFFF : 0xFFAA00
        ));

        for (LaneType lane : LaneType.values()) {
            boolean up = bridge.isLaneActive(lane);
            LaneMetrics lm = metrics.lane(lane);
            String rtt;
            if (lane == LaneType.CRITICAL) {
                rtt = criticalLatency >= 0 ? criticalLatency + "ms" : "MAIN";
            } else {
                rtt = lm.rttMillis() >= 0 ? String.format(Locale.ROOT, "%.0fms", lm.rttMillis()) : "--";
            }
            lines.add(new HudLine(
                    String.format(Locale.ROOT, "%-4s %s | %s", lane.shortLabel(), up ? "●" : "○", rtt),
                    up ? 0x55FF55 : 0x777777
            ));
        }

        Font font = mc.font;
        int padding = 4;
        int lineHeight = 10;
        int boxWidth = 0;
        for (HudLine line : lines) {
            boxWidth = Math.max(boxWidth, font.width(line.text));
        }
        boxWidth += padding * 2;
        int boxHeight = lines.size() * lineHeight + padding * 2;

        int screenW = graphics.guiWidth();
        int screenH = graphics.guiHeight();
        HudCorner corner = ClientConfig.HUD_CORNER.get();

        int x = switch (corner) {
            case TOP_LEFT, BOTTOM_LEFT -> 6;
            case TOP_RIGHT, BOTTOM_RIGHT -> screenW - boxWidth - 6;
        };
        int y = switch (corner) {
            case TOP_LEFT, TOP_RIGHT -> 6;
            case BOTTOM_LEFT, BOTTOM_RIGHT -> screenH - boxHeight - 6;
        };

        graphics.fill(x, y, x + boxWidth, y + boxHeight, 0x90101418);
        int cursorY = y + padding;
        for (HudLine line : lines) {
            graphics.drawString(font, line.text, x + padding, cursorY, line.color, true);
            cursorY += lineHeight;
        }
    }

    private record HudLine(String text, int color) {
    }
}