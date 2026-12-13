package com.vcraft.glass.client;

import com.vcraft.glass.GlassFx;
import com.vcraft.glass.bridge.VCraftBridge;
import com.vcraft.glass.core.GlassConfig;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;

public final class GlassClient implements ClientModInitializer {
    private static VCraftBridge bridge;

    @Override
    public void onInitializeClient() {
        GlassConfig cfg = GlassConfig.init(FabricLoader.getInstance().getConfigDir().resolve("vcraft-glass.json"));
        GlassFx.bind(cfg);
        bridge = new VCraftBridge();
        cfg.addListener(bridge);

        // VCraft finishes its own setup at CLIENT_STARTED; push our saved state after that so ours wins.
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> bridge.applyAll(cfg));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            bridge.tick();
            cfg.tick();
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> cfg.flush());
    }

    static String statusLine() {
        return bridge != null && bridge.isAttached() ? "VCraft Lite: connected" : "VCraft Lite: not found";
    }
}
