package com.niixlabs.netlanes.bridge;

public interface ConnectionBridgeHolder {
    ConnectionBridge netlanes$getBridge();

    ConnectionBridge netlanes$getOrCreateBridge();
}