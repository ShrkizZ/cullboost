package dev.cullboost;

import net.fabricmc.api.ClientModInitializer;

import java.util.Objects;

/** Fabric client entrypoint and renderer-adapter registry. */
public final class CullBoostClient implements ClientModInitializer {
    private static TerrainCullingEngine engine;
    private static CullBoostConfig config;
    private static SodiumCompatibility sodium;
    private static ChunkHealthWatchdog watchdog;
    private static TerrainCullingEngine.RendererAdapter adapter;

    @Override
    public void onInitializeClient() {
        config = CullBoostConfig.load();
        sodium = SodiumCompatibility.detect();
        engine = new TerrainCullingEngine(config, sodium);
        watchdog = new ChunkHealthWatchdog(config);
        System.out.println("[CullBoost] v1.1.0-mc26.3 initialized. " + sodium.summary(config));
        System.out.println("[CullBoost] Waiting for a compatible terrain renderer adapter; no chunks are scanned until one registers.");
    }

    public static TerrainCullingEngine engine() {
        if (engine == null) throw new IllegalStateException("CullBoost is not initialized");
        return engine;
    }

    public static CullBoostConfig config() {
        if (config == null) throw new IllegalStateException("CullBoost is not initialized");
        return config;
    }

    public static SodiumCompatibility sodiumCompatibility() {
        if (sodium == null) throw new IllegalStateException("CullBoost is not initialized");
        return sodium;
    }

    /** Called by a version-pinned Vanilla or Sodium adapter during its initialization. */
    public static synchronized boolean registerRendererAdapter(TerrainCullingEngine.RendererAdapter candidate) {
        Objects.requireNonNull(candidate, "candidate");
        if (!candidate.supportsTerrainSnapshots()) return false;
        adapter = candidate;
        candidate.onCullBoostReady(engine());
        System.out.println("[CullBoost] Registered renderer adapter: " + candidate.rendererId());
        return true;
    }

    /** Called from the adapter's client tick hook; never call from a worker thread. */
    public static void tickRendererAdapter() {
        TerrainCullingEngine.RendererAdapter current = adapter;
        if (current != null && watchdog != null) watchdog.tick(current, System.nanoTime());
    }

    public static ChunkHealthWatchdog.Snapshot watchdogSnapshot() {
        return watchdog == null ? new ChunkHealthWatchdog.Snapshot(0, 0, 0, 0, 0, 0) : watchdog.snapshot();
    }
}
