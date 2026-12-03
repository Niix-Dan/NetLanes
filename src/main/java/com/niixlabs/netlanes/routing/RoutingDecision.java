package com.niixlabs.netlanes.routing;

import com.niixlabs.netlanes.protocol.LaneType;

public record RoutingDecision(
        LaneType lane,
        String namespace,
        boolean dependsOnWorld
) {
    public static RoutingDecision critical() {
        return new RoutingDecision(LaneType.CRITICAL, null, false);
    }

    public static RoutingDecision world() {
        return new RoutingDecision(LaneType.WORLD, null, false);
    }

    public static RoutingDecision mod(LaneType lane, String namespace, boolean dependsOnWorld) {
        return new RoutingDecision(lane, namespace, dependsOnWorld);
    }
}