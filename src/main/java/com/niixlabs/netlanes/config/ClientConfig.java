package com.niixlabs.netlanes.config;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class ClientConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue ENABLED;
    public static final ModConfigSpec.BooleanValue SYNC_MOD_PAYLOADS_TO_WORLD_LANE;
    public static final ModConfigSpec.IntValue CONNECT_TIMEOUT_MS;
    public static final ModConfigSpec.IntValue HEARTBEAT_INTERVAL_SECONDS;
    public static final ModConfigSpec.IntValue PING_PROBE_INTERVAL_SECONDS;
    public static final ModConfigSpec.IntValue MAX_REORDER_HOLD_MS;
    public static final ModConfigSpec.IntValue BULK_COALESCE_WINDOW_MS;
    public static final ModConfigSpec.IntValue BULK_COALESCE_MAX_PACKETS;
    public static final ModConfigSpec.BooleanValue TCP_NO_DELAY_ON_BULK_LANES;
    public static final ModConfigSpec.BooleanValue AUTO_RECONNECT_DROPPED_LANES;
    public static final ModConfigSpec.BooleanValue HUD_ENABLED;
    public static final ModConfigSpec.EnumValue<HudCorner> HUD_CORNER;
    public static final ModConfigSpec.IntValue AUTO_DEMOTION_BYTES_PER_SECOND;
    public static final ModConfigSpec.IntValue AUTO_DEMOTION_PACKETS_PER_SECOND;
    public static final ModConfigSpec.IntValue AUTO_PROMOTION_COOLDOWN_SECONDS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> PINNED_CRITICAL_NAMESPACES;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> PINNED_INTERACTIVE_NAMESPACES;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> PINNED_BULK_NAMESPACES;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.push("tunnels");
        ENABLED = builder.define("enabled", true);
        SYNC_MOD_PAYLOADS_TO_WORLD_LANE = builder.define("syncModPayloadsToWorldLane", false);
        CONNECT_TIMEOUT_MS = builder.defineInRange("connectTimeoutMs", 5000, 1000, 20000);
        HEARTBEAT_INTERVAL_SECONDS = builder.defineInRange("heartbeatIntervalSeconds", 15, 5, 60);
        PING_PROBE_INTERVAL_SECONDS = builder.defineInRange("pingProbeIntervalSeconds", 5, 1, 60);
        MAX_REORDER_HOLD_MS = builder.defineInRange("maxReorderHoldMs", 2500, 250, 15000);
        BULK_COALESCE_WINDOW_MS = builder.defineInRange("bulkCoalesceWindowMs", 4, 0, 50);
        BULK_COALESCE_MAX_PACKETS = builder.defineInRange("bulkCoalesceMaxPackets", 16, 1, 128);
        TCP_NO_DELAY_ON_BULK_LANES = builder.define("tcpNoDelayOnBulkLanes", false);
        AUTO_RECONNECT_DROPPED_LANES = builder.define("autoReconnectDroppedLanes", true);
        builder.pop();

        builder.push("hud");
        HUD_ENABLED = builder.define("enabled", false);
        HUD_CORNER = builder.defineEnum("corner", HudCorner.TOP_RIGHT);
        builder.pop();

        builder.push("routing");
        AUTO_DEMOTION_BYTES_PER_SECOND = builder.defineInRange("autoDemotionBytesPerSecond", 32768, 2048, 4194304);
        AUTO_DEMOTION_PACKETS_PER_SECOND = builder.defineInRange("autoDemotionPacketsPerSecond", 60, 10, 2000);
        AUTO_PROMOTION_COOLDOWN_SECONDS = builder.defineInRange("autoPromotionCooldownSeconds", 10, 2, 120);
        PINNED_CRITICAL_NAMESPACES = builder.defineListAllowEmpty(
                "pinnedCriticalNamespaces",
                List.of("minecraft", "neoforge", "netlanes"),
                () -> "",
                entry -> entry instanceof String
        );
        PINNED_INTERACTIVE_NAMESPACES = builder.defineListAllowEmpty(
                "pinnedInteractiveNamespaces",
                List.of(),
                () -> "",
                entry -> entry instanceof String
        );
        PINNED_BULK_NAMESPACES = builder.defineListAllowEmpty(
                "pinnedBulkNamespaces",
                List.of(),
                () -> "",
                entry -> entry instanceof String
        );
        builder.pop();

        SPEC = builder.build();
    }

    private ClientConfig() {
    }

    public static RoutingPolicy asPolicy(
            boolean worldEnabled,
            boolean modInteractiveEnabled,
            boolean modBulkEnabled,
            int maxFrameBytes,
            CompressionMode compressionMode,
            int compressionThreshold,
            int compressionLevel
    ) {
        return new RoutingPolicy() {
            @Override
            public boolean isEnabled() {
                return ENABLED.get();
            }

            @Override
            public boolean isWorldLaneEnabled() {
                return worldEnabled;
            }

            @Override
            public boolean isModInteractiveLaneEnabled() {
                return modInteractiveEnabled;
            }

            @Override
            public boolean isModBulkLaneEnabled() {
                return modBulkEnabled;
            }

            @Override
            public boolean syncModPayloadsToWorldLane() {
                return SYNC_MOD_PAYLOADS_TO_WORLD_LANE.get();
            }

            @Override
            public int heartbeatIntervalSeconds() {
                return HEARTBEAT_INTERVAL_SECONDS.get();
            }

            @Override
            public int pingProbeIntervalSeconds() {
                return PING_PROBE_INTERVAL_SECONDS.get();
            }

            @Override
            public int maxFrameBytes() {
                return maxFrameBytes;
            }

            @Override
            public int maxReorderHoldMs() {
                return MAX_REORDER_HOLD_MS.get();
            }

            @Override
            public int bulkCoalesceWindowMs() {
                return BULK_COALESCE_WINDOW_MS.get();
            }

            @Override
            public int bulkCoalesceMaxPackets() {
                return BULK_COALESCE_MAX_PACKETS.get();
            }

            @Override
            public CompressionMode compressionMode() {
                return compressionMode;
            }

            @Override
            public int compressionThresholdBytes() {
                return compressionThreshold;
            }

            @Override
            public int compressionLevel() {
                return compressionLevel;
            }

            @Override
            public int autoDemotionBytesPerSecond() {
                return AUTO_DEMOTION_BYTES_PER_SECOND.get();
            }

            @Override
            public int autoDemotionPacketsPerSecond() {
                return AUTO_DEMOTION_PACKETS_PER_SECOND.get();
            }

            @Override
            public int autoPromotionCooldownSeconds() {
                return AUTO_PROMOTION_COOLDOWN_SECONDS.get();
            }

            @Override
            public Set<String> pinnedCriticalNamespaces() {
                return new HashSet<>(PINNED_CRITICAL_NAMESPACES.get());
            }

            @Override
            public Set<String> pinnedInteractiveNamespaces() {
                return new HashSet<>(PINNED_INTERACTIVE_NAMESPACES.get());
            }

            @Override
            public Set<String> pinnedBulkNamespaces() {
                return new HashSet<>(PINNED_BULK_NAMESPACES.get());
            }
        };
    }
}