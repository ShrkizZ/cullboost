package dev.cullboost;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** User-editable client settings. Effective settings are resolved separately from stored preferences. */
public final class CullBoostConfig {
    public enum Feature {
        HIERARCHICAL_TERRAIN_CULLING,
        CHUNK_OCCLUSION_MASKS,
        TEMPORAL_CULLING,
        PREDICTIVE_OCCLUSION,
        VEGETATION_GROUPING,
        CAVE_PORTAL_VISIBILITY,
        ADAPTIVE_CULLING,
        CHUNK_HEALTH_WATCHDOG
    }

    private static final String FILE_NAME = "cullboost.properties";

    public volatile boolean enabled = true;
    public volatile boolean hierarchicalCulling = true;
    public volatile boolean chunkOcclusionMasks = true;
    public volatile boolean temporalCulling = true;
    public volatile boolean predictiveOcclusion = true;
    public volatile boolean vegetationGrouping = true;
    public volatile boolean cavePortalVisibility = true;
    public volatile boolean adaptiveCulling = true;
    public volatile boolean healthWatchdog = true;
    public volatile boolean autoRepairChunks = true;
    public volatile boolean fullReloadFallback = true;
    public volatile boolean autoSodiumCompatibility = true;
    public volatile boolean debugOverlay = false;
    public volatile boolean entityBudget = true;
    public volatile boolean particleBudget = true;
    public volatile boolean dynamicRenderDistance = true;
    public volatile boolean compactMeshHints = true;
    public volatile boolean incrementalUpdates = true;
    public volatile boolean drawBatching = true;
    public volatile boolean autoBenchmark = true;
    public volatile boolean gpuCompute = true;
    /** 0 means use all logical processors available to the JVM. */
    public volatile int workerThreads = 0;

    public volatile int scanIntervalMs = 1000;
    public volatile int chunksPerScan = 32;
    public volatile int repairCooldownSeconds = 10;
    public volatile int maxRepairAttempts = 2;
    public volatile int fullReloadCooldownSeconds = 60;
    public volatile int targetFrameTimeMs = 17;
    public volatile double initialCullingStrength = 0.65;

    private final Path file;

    public CullBoostConfig(Path file) {
        this.file = file;
    }

    public static CullBoostConfig load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
        CullBoostConfig config = new CullBoostConfig(path);
        config.read();
        return config;
    }

    public boolean isFeatureEnabled(Feature feature) {
        if (!enabled) return false;
        return switch (feature) {
            case HIERARCHICAL_TERRAIN_CULLING -> hierarchicalCulling;
            case CHUNK_OCCLUSION_MASKS -> chunkOcclusionMasks;
            case TEMPORAL_CULLING -> temporalCulling;
            case PREDICTIVE_OCCLUSION -> predictiveOcclusion;
            case VEGETATION_GROUPING -> vegetationGrouping;
            case CAVE_PORTAL_VISIBILITY -> cavePortalVisibility;
            case ADAPTIVE_CULLING -> adaptiveCulling;
            case CHUNK_HEALTH_WATCHDOG -> healthWatchdog;
        };
    }

    public synchronized void save() {
        Properties p = new Properties();
        p.setProperty("enabled", Boolean.toString(enabled));
        p.setProperty("hierarchicalCulling", Boolean.toString(hierarchicalCulling));
        p.setProperty("chunkOcclusionMasks", Boolean.toString(chunkOcclusionMasks));
        p.setProperty("temporalCulling", Boolean.toString(temporalCulling));
        p.setProperty("predictiveOcclusion", Boolean.toString(predictiveOcclusion));
        p.setProperty("vegetationGrouping", Boolean.toString(vegetationGrouping));
        p.setProperty("cavePortalVisibility", Boolean.toString(cavePortalVisibility));
        p.setProperty("adaptiveCulling", Boolean.toString(adaptiveCulling));
        p.setProperty("healthWatchdog", Boolean.toString(healthWatchdog));
        p.setProperty("autoRepairChunks", Boolean.toString(autoRepairChunks));
        p.setProperty("fullReloadFallback", Boolean.toString(fullReloadFallback));
        p.setProperty("autoSodiumCompatibility", Boolean.toString(autoSodiumCompatibility));
        p.setProperty("debugOverlay", Boolean.toString(debugOverlay));
        p.setProperty("entityBudget", Boolean.toString(entityBudget));
        p.setProperty("particleBudget", Boolean.toString(particleBudget));
        p.setProperty("dynamicRenderDistance", Boolean.toString(dynamicRenderDistance));
        p.setProperty("compactMeshHints", Boolean.toString(compactMeshHints));
        p.setProperty("incrementalUpdates", Boolean.toString(incrementalUpdates));
        p.setProperty("drawBatching", Boolean.toString(drawBatching));
        p.setProperty("autoBenchmark", Boolean.toString(autoBenchmark));
        p.setProperty("gpuCompute", Boolean.toString(gpuCompute));
        p.setProperty("workerThreads", Integer.toString(workerThreads));
        p.setProperty("scanIntervalMs", Integer.toString(scanIntervalMs));
        p.setProperty("chunksPerScan", Integer.toString(chunksPerScan));
        p.setProperty("repairCooldownSeconds", Integer.toString(repairCooldownSeconds));
        p.setProperty("maxRepairAttempts", Integer.toString(maxRepairAttempts));
        p.setProperty("fullReloadCooldownSeconds", Integer.toString(fullReloadCooldownSeconds));
        p.setProperty("targetFrameTimeMs", Integer.toString(targetFrameTimeMs));
        p.setProperty("initialCullingStrength", Double.toString(initialCullingStrength));
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file)) {
                p.store(writer, "CullBoost client configuration");
            }
        } catch (IOException e) {
            System.err.println("[CullBoost] Could not save config: " + e.getMessage());
        }
    }

    private synchronized void read() {
        if (!Files.isRegularFile(file)) {
            save();
            return;
        }
        Properties p = new Properties();
        try (Reader reader = Files.newBufferedReader(file)) {
            p.load(reader);
            enabled = bool(p, "enabled", enabled);
            hierarchicalCulling = bool(p, "hierarchicalCulling", hierarchicalCulling);
            chunkOcclusionMasks = bool(p, "chunkOcclusionMasks", chunkOcclusionMasks);
            temporalCulling = bool(p, "temporalCulling", temporalCulling);
            predictiveOcclusion = bool(p, "predictiveOcclusion", predictiveOcclusion);
            vegetationGrouping = bool(p, "vegetationGrouping", vegetationGrouping);
            cavePortalVisibility = bool(p, "cavePortalVisibility", cavePortalVisibility);
            adaptiveCulling = bool(p, "adaptiveCulling", adaptiveCulling);
            healthWatchdog = bool(p, "healthWatchdog", healthWatchdog);
            autoRepairChunks = bool(p, "autoRepairChunks", autoRepairChunks);
            fullReloadFallback = bool(p, "fullReloadFallback", fullReloadFallback);
            autoSodiumCompatibility = bool(p, "autoSodiumCompatibility", autoSodiumCompatibility);
            debugOverlay = bool(p, "debugOverlay", debugOverlay);
            entityBudget = bool(p, "entityBudget", entityBudget);
            particleBudget = bool(p, "particleBudget", particleBudget);
            dynamicRenderDistance = bool(p, "dynamicRenderDistance", dynamicRenderDistance);
            compactMeshHints = bool(p, "compactMeshHints", compactMeshHints);
            incrementalUpdates = bool(p, "incrementalUpdates", incrementalUpdates);
            drawBatching = bool(p, "drawBatching", drawBatching);
            autoBenchmark = bool(p, "autoBenchmark", autoBenchmark);
            gpuCompute = bool(p, "gpuCompute", gpuCompute);
            workerThreads = clamp(integer(p, "workerThreads", workerThreads), 0, 64);
            scanIntervalMs = clamp(integer(p, "scanIntervalMs", scanIntervalMs), 100, 10000);
            chunksPerScan = clamp(integer(p, "chunksPerScan", chunksPerScan), 1, 512);
            repairCooldownSeconds = clamp(integer(p, "repairCooldownSeconds", repairCooldownSeconds), 1, 300);
            maxRepairAttempts = clamp(integer(p, "maxRepairAttempts", maxRepairAttempts), 1, 10);
            fullReloadCooldownSeconds = clamp(integer(p, "fullReloadCooldownSeconds", fullReloadCooldownSeconds), 10, 600);
            targetFrameTimeMs = clamp(integer(p, "targetFrameTimeMs", targetFrameTimeMs), 8, 100);
            initialCullingStrength = clamp(decimal(p, "initialCullingStrength", initialCullingStrength), 0.05, 1.0);
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("[CullBoost] Could not load config; using safe defaults: " + e.getMessage());
        }
    }

    private static boolean bool(Properties p, String key, boolean fallback) {
        String value = p.getProperty(key);
        return value == null ? fallback : Boolean.parseBoolean(value);
    }

    private static int integer(Properties p, String key, int fallback) {
        try { return Integer.parseInt(p.getProperty(key, Integer.toString(fallback)).trim()); }
        catch (NumberFormatException ignored) { return fallback; }
    }

    private static double decimal(Properties p, String key, double fallback) {
        try { return Double.parseDouble(p.getProperty(key, Double.toString(fallback)).trim()); }
        catch (NumberFormatException ignored) { return fallback; }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clamp(double value, double min, double max) {
        if (!Double.isFinite(value)) return min;
        return Math.max(min, Math.min(max, value));
    }
}
