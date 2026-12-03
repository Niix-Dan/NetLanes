package com.niixlabs.netlanes.config;

import java.util.Set;

public interface RoutingPolicy {
    boolean isEnabled();

    boolean isWorldLaneEnabled();

    boolean isModInteractiveLaneEnabled();

    boolean isModBulkLaneEnabled();

    boolean syncModPayloadsToWorldLane();

    int heartbeatIntervalSeconds();

    int pingProbeIntervalSeconds();

    int maxFrameBytes();

    int maxReorderHoldMs();

    int bulkCoalesceWindowMs();

    int bulkCoalesceMaxPackets();

    CompressionMode compressionMode();

    int compressionThresholdBytes();

    int compressionLevel();

    int autoDemotionBytesPerSecond();

    int autoDemotionPacketsPerSecond();

    int autoPromotionCooldownSeconds();

    Set<String> pinnedCriticalNamespaces();

    Set<String> pinnedInteractiveNamespaces();

    Set<String> pinnedBulkNamespaces();
}