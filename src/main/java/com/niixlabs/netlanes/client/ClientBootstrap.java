package com.niixlabs.netlanes.client;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;

public final class ClientBootstrap {

    private ClientBootstrap() {
    }

    public static void init(IEventBus modEventBus) {
        modEventBus.addListener(NetLanesHudOverlay::register);
        NeoForge.EVENT_BUS.addListener(ClientCommands::register);
    }
}