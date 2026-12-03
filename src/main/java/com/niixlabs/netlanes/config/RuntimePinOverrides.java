package com.niixlabs.netlanes.config;

import com.niixlabs.netlanes.protocol.LaneType;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class RuntimePinOverrides {
    private final Map<String, LaneType> pins = new ConcurrentHashMap<>();

    public void pin(String namespace, LaneType lane) {
        pins.put(namespace, lane);
    }

    public void unpin(String namespace) {
        pins.remove(namespace);
    }

    public LaneType get(String namespace) {
        return pins.get(namespace);
    }

    public void clear() {
        pins.clear();
    }
}