package com.niixlabs.netlanes.config;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class ServerConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue ENABLED;
    public static final ModConfigSpec.BooleanValue WORLD_LANE_ENABLED;
    public static final ModConfigSpec.BooleanValue MOD_INTERACTIVE_LANE_ENABLED;
    public static final ModConfigSpec.BooleanValue MOD_BULK_LANE_ENABLED;
    public static final ModConfigSpec.BooleanValue SYNC_MOD_PAYLOADS_TO_WORLD_LANE;
    public static final ModConfigSpec.BooleanValue STRICT_IP_MATCH;
    public static final ModConfigSpec.IntValue HANDSHAKE_TIMEOUT_SECONDS;
    public static final ModConfigSpec.IntValue HEARTBEAT_INTERVAL_SECONDS;
    public static final ModConfigSpec.IntValue PING_PROBE_INTERVAL_SECONDS;
    public static final ModConfigSpec.IntValue MAX_FRAME_BYTES;
    public static final ModConfigSpec.IntValue MAX_REORDER_HOLD_MS;
    public static final ModConfigSpec.IntValue BULK_COALESCE_WINDOW_MS;
    public static final ModConfigSpec.IntValue BULK_COALESCE_MAX_PACKETS;
    public static final ModConfigSpec.EnumValue<CompressionMode> COMPRESSION_MODE;
    public static final ModConfigSpec.IntValue COMPRESSION_THRESHOLD_BYTES;
    public static final ModConfigSpec.IntValue COMPRESSION_LEVEL;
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
        WORLD_LANE_ENABLED = builder.define("worldLaneEnabled", true);
        MOD_INTERACTIVE_LANE_ENABLED = builder.define("modInteractiveLaneEnabled", true);
        MOD_BULK_LANE_ENABLED = builder.define("modBulkLaneEnabled", true);
        SYNC_MOD_PAYLOADS_TO_WORLD_LANE = builder.define("syncModPayloadsToWorldLane", false);
        STRICT_IP_MATCH = builder.define("strictIpMatch", true);
        HANDSHAKE_TIMEOUT_SECONDS = builder.defineInRange("handshakeTimeoutSeconds", 15, 3, 60);
        HEARTBEAT_INTERVAL_SECONDS = builder.defineInRange("heartbeatIntervalSeconds", 15, 5, 60);
        PING_PROBE_INTERVAL_SECONDS = builder.defineInRange("pingProbeIntervalSeconds", 5, 1, 60);
        MAX_FRAME_BYTES = builder.defineInRange("maxFrameBytes", 8388608, 1048576, 67108864);
        MAX_REORDER_HOLD_MS = builder.defineInRange("maxReorderHoldMs", 2500, 250, 15000);
        BULK_COALESCE_WINDOW_MS = builder.defineInRange("bulkCoalesceWindowMs", 4, 0, 50);
        BULK_COALESCE_MAX_PACKETS = builder.defineInRange("bulkCoalesceMaxPackets", 16, 1, 128);
        builder.pop();

        builder.push("compression");
        COMPRESSION_MODE = builder.defineEnum("mode", CompressionMode.ZSTD);
        COMPRESSION_THRESHOLD_BYTES = builder.defineInRange("thresholdBytes", 256, 0, 65536);
        COMPRESSION_LEVEL = builder.defineInRange("level", 3, 1, 19);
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

    private ServerConfig() {
    }

    public static RoutingPolicy asPolicy() {
        return new RoutingPolicy() {
            @Override
            public boolean isEnabled() {
                return ENABLED.get();
            }

            @Override
            public boolean isWorldLaneEnabled() {
                return WORLD_LANE_ENABLED.get();
            }

            @Override
            public boolean isModInteractiveLaneEnabled() {
                return MOD_INTERACTIVE_LANE_ENABLED.get();
            }

            @Override
            public boolean isModBulkLaneEnabled() {
                return MOD_BULK_LANE_ENABLED.get();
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
                return MAX_FRAME_BYTES.get();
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
                return COMPRESSION_MODE.get();
            }

            @Override
            public int compressionThresholdBytes() {
                return COMPRESSION_THRESHOLD_BYTES.get();
            }

            @Override
            public int compressionLevel() {
                return COMPRESSION_LEVEL.get();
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