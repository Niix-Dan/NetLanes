package com.niixlabs.netlanes.routing;

import com.niixlabs.netlanes.config.RoutingPolicy;
import com.niixlabs.netlanes.config.RuntimePinOverrides;
import com.niixlabs.netlanes.protocol.LaneType;
import net.minecraft.network.protocol.Packet;

public final class AutoDemotionRouter {
    private final PacketClassifier classifier;
    private final RoutingPolicy policy;
    private final NamespaceTrafficTracker trafficTracker;
    private final RuntimePinOverrides pinOverrides;

    public AutoDemotionRouter(
            PacketClassifier classifier,
            RoutingPolicy policy,
            NamespaceTrafficTracker trafficTracker,
            RuntimePinOverrides pinOverrides
    ) {
        this.classifier = classifier;
        this.policy = policy;
        this.trafficTracker = trafficTracker;
        this.pinOverrides = pinOverrides;
    }

    public RoutingDecision route(Packet<?> packet) {
        if (!policy.isEnabled() || classifier.isControlPacket(packet)) {
            return RoutingDecision.critical();
        }

        if (classifier.isWorldPacket(packet)) {
            return policy.isWorldLaneEnabled() ? RoutingDecision.world() : RoutingDecision.critical();
        }

        String namespace = classifier.extractModNamespace(packet);
        if (namespace == null) {
            return RoutingDecision.critical();
        }

        boolean syncWorld = policy.syncModPayloadsToWorldLane();
        trafficTracker.recordPacket(namespace);

        LaneType runtimePin = pinOverrides != null ? pinOverrides.get(namespace) : null;
        if (runtimePin != null) {
            RoutingDecision pinned = applyExplicitLane(runtimePin, namespace, syncWorld);
            trafficTracker.recordAssignedLane(namespace, pinned.lane());
            return pinned;
        }

        if (policy.pinnedCriticalNamespaces().contains(namespace)) {
            trafficTracker.recordAssignedLane(namespace, LaneType.CRITICAL);
            return RoutingDecision.critical();
        }

        if (policy.pinnedBulkNamespaces().contains(namespace)) {
            RoutingDecision bulk = applyExplicitLane(LaneType.MOD_BULK, namespace, syncWorld);
            trafficTracker.recordAssignedLane(namespace, bulk.lane());
            return bulk;
        }

        if (policy.pinnedInteractiveNamespaces().contains(namespace)) {
            RoutingDecision interactive = fallbackInteractiveOrCritical(namespace, syncWorld);
            trafficTracker.recordAssignedLane(namespace, interactive.lane());
            return interactive;
        }

        boolean demoted = trafficTracker.isDemoted(
                namespace,
                policy.autoDemotionBytesPerSecond(),
                policy.autoDemotionPacketsPerSecond(),
                policy.autoPromotionCooldownSeconds()
        );

        RoutingDecision decision = (demoted && policy.isModBulkLaneEnabled())
                ? RoutingDecision.mod(LaneType.MOD_BULK, namespace, syncWorld)
                : fallbackInteractiveOrCritical(namespace, syncWorld);

        trafficTracker.recordAssignedLane(namespace, decision.lane());
        return decision;
    }

    public void recordEncodedBytes(String namespace, int bytes) {
        if (namespace != null && bytes > 0) {
            trafficTracker.recordBytes(namespace, bytes);
        }
    }

    public PacketClassifier classifier() {
        return classifier;
    }

    private RoutingDecision applyExplicitLane(LaneType lane, String namespace, boolean syncWorld) {
        return switch (lane) {
            case CRITICAL -> RoutingDecision.critical();
            case WORLD -> policy.isWorldLaneEnabled()
                    ? RoutingDecision.mod(LaneType.WORLD, namespace, false)
                    : RoutingDecision.critical();
            case MOD_INTERACTIVE -> fallbackInteractiveOrCritical(namespace, syncWorld);
            case MOD_BULK -> policy.isModBulkLaneEnabled()
                    ? RoutingDecision.mod(LaneType.MOD_BULK, namespace, syncWorld)
                    : fallbackInteractiveOrCritical(namespace, syncWorld);
        };
    }

    private RoutingDecision fallbackInteractiveOrCritical(String namespace, boolean syncWorld) {
        if (policy.isModInteractiveLaneEnabled()) {
            return RoutingDecision.mod(LaneType.MOD_INTERACTIVE, namespace, syncWorld);
        }
        if (policy.isModBulkLaneEnabled()) {
            return RoutingDecision.mod(LaneType.MOD_BULK, namespace, syncWorld);
        }
        return RoutingDecision.critical();
    }
}