package dev.cullboost;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Small, dependency-free configuration for CullBoost.
 *
 * The file is deliberately properties-based so a damaged or hand-edited
 * config can be recovered without affecting the game.
 */
public final class CullBoostConfig {
    private static final String FILE_NAME = "cullboost.properties";

    public static boolean enabled = true;
    public static boolean visibilityCulling = true;
    public static boolean particleVisibilityCulling = true;
    public static boolean blockEntityVisibilityCulling = true;
    public static boolean signTextDistanceCulling = true;
    public static boolean debugHud = false;

    public static int maxRaysPerFrame = 256;
    public static int maxBlockChecksPerFrame = 4096;
    public static int cacheTtlMs = 180;
    public static int maxCacheEntries = 32768;

    public static double alwaysShowDistance = 8.0;
    public static double maxCheckDistance = 96.0;

    private static Path configPath;

    private CullBoostConfig() {
    }

    public static void load() {
        configPath = FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
        Properties properties = new Properties();

        try {
            Files.createDirectories(configPath.getParent());
            if (Files.exists(configPath)) {
                try (InputStream input = Files.newInputStream(configPath)) {
                    properties.load(input);
                }
            }

            enabled = getBoolean(properties, "enabled", true);
            visibilityCulling = getBoolean(properties, "visibilityCulling", true);
            particleVisibilityCulling = getBoolean(properties, "particleVisibilityCulling", true);
            blockEntityVisibilityCulling = getBoolean(properties, "blockEntityVisibilityCulling", true);
            signTextDistanceCulling = getBoolean(properties, "signTextDistanceCulling", true);
            debugHud = getBoolean(properties, "debugHud", false);

            maxRaysPerFrame = getInt(properties, "maxRaysPerFrame", 256, 16, 4096);
            maxBlockChecksPerFrame = getInt(properties, "maxBlockChecksPerFrame", 4096, 256, 65536);
            cacheTtlMs = getInt(properties, "cacheTtlMs", 180, 25, 2000);
            maxCacheEntries = getInt(properties, "maxCacheEntries", 32768, 1024, 262144);

            alwaysShowDistance = getDouble(properties, "alwaysShowDistance", 8.0, 0.0, 32.0);
            maxCheckDistance = getDouble(properties, "maxCheckDistance", 96.0, 16.0, 256.0);

            save();
        } catch (IOException exception) {
            System.err.println("[CullBoost] Could not load config: " + exception.getMessage());
        }
    }

    public static void save() {
        if (configPath == null) {
            configPath = FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
        }

        Properties properties = new Properties();
        properties.setProperty("enabled", Boolean.toString(enabled));
        properties.setProperty("visibilityCulling", Boolean.toString(visibilityCulling));
        properties.setProperty("particleVisibilityCulling", Boolean.toString(particleVisibilityCulling));
        properties.setProperty("blockEntityVisibilityCulling", Boolean.toString(blockEntityVisibilityCulling));
        properties.setProperty("signTextDistanceCulling", Boolean.toString(signTextDistanceCulling));
        properties.setProperty("debugHud", Boolean.toString(debugHud));
        properties.setProperty("maxRaysPerFrame", Integer.toString(maxRaysPerFrame));
        properties.setProperty("maxBlockChecksPerFrame", Integer.toString(maxBlockChecksPerFrame));
        properties.setProperty("cacheTtlMs", Integer.toString(cacheTtlMs));
        properties.setProperty("maxCacheEntries", Integer.toString(maxCacheEntries));
        properties.setProperty("alwaysShowDistance", Double.toString(alwaysShowDistance));
        properties.setProperty("maxCheckDistance", Double.toString(maxCheckDistance));

        try {
            Files.createDirectories(configPath.getParent());
            try (OutputStream output = Files.newOutputStream(configPath)) {
                properties.store(output, "CullBoost 2.0 configuration");
            }
        } catch (IOException exception) {
            System.err.println("[CullBoost] Could not save config: " + exception.getMessage());
        }
    }

    private static boolean getBoolean(Properties properties, String key, boolean fallback) {
        String value = properties.getProperty(key);
        return value == null ? fallback : Boolean.parseBoolean(value.trim());
    }

    private static int getInt(Properties properties, String key, int fallback, int min, int max) {
        try {
            return Math.max(min, Math.min(max,
                    Integer.parseInt(properties.getProperty(key, Integer.toString(fallback)).trim())));
        } catch (RuntimeException exception) {
            return fallback;
        }
    }

    private static double getDouble(Properties properties, String key, double fallback,
                                    double min, double max) {
        try {
            double value = Double.parseDouble(properties.getProperty(key, Double.toString(fallback)).trim());
            if (!Double.isFinite(value)) return fallback;
            return Math.max(min, Math.min(max, value));
        } catch (RuntimeException exception) {
            return fallback;
        }
    }
}
