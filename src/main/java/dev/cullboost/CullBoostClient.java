package dev.cullboost;

import net.fabricmc.api.ClientModInitializer;

/** Fabric entry point. Renderer integrations register separately through the adapter SPI. */
public final class CullBoostClient implements ClientModInitializer {
    private static TerrainCullingEngine engine;
    @Override public void onInitializeClient() {
        engine = new TerrainCullingEngine();
        System.out.println("[CullBoost] v1.0 Alpha 1 terrain engine initialized. Waiting for a compatible renderer adapter.");
    }
    public static TerrainCullingEngine engine() {
        if (engine == null) throw new IllegalStateException("CullBoost is not initialized");
        return engine;
    }
}
