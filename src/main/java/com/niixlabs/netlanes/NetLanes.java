package com.niixlabs.netlanes;

import com.niixlabs.netlanes.bridge.NetworkLifecycleEvents;
import com.niixlabs.netlanes.client.ClientBootstrap;
import com.niixlabs.netlanes.command.NetLanesCommands;
import com.niixlabs.netlanes.config.ClientConfig;
import com.niixlabs.netlanes.config.RuntimePinOverrides;
import com.niixlabs.netlanes.config.ServerConfig;
import com.niixlabs.netlanes.protocol.payload.NetLanesPayloads;
import com.niixlabs.netlanes.tunnel.TunnelSessionRegistry;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;

@Mod(NetLanes.MOD_ID)
public final class NetLanes {
    public static final String MOD_ID = "netlanes";

    private static final TunnelSessionRegistry SESSION_REGISTRY = new TunnelSessionRegistry();
    private static final RuntimePinOverrides PIN_OVERRIDES = new RuntimePinOverrides();

    public NetLanes(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.SERVER, ServerConfig.SPEC);
        modContainer.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);

        modEventBus.addListener(NetLanesPayloads::register);
        NeoForge.EVENT_BUS.register(new NetworkLifecycleEvents(SESSION_REGISTRY));
        NeoForge.EVENT_BUS.addListener(NetLanesCommands::register);

        if (FMLEnvironment.dist == Dist.CLIENT) {
            ClientBootstrap.init(modEventBus);
        }
    }

    public static TunnelSessionRegistry sessionRegistry() {
        return SESSION_REGISTRY;
    }

    public static RuntimePinOverrides pinOverrides() {
        return PIN_OVERRIDES;
    }
}