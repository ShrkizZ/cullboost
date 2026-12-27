package dev.cullboost;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Version-aware ownership policy. It never writes to Sodium's private config or internals:
 * overlapping CullBoost features are simply not scheduled when Sodium owns the same work.
 */
public final class SodiumCompatibility {
    private static final Pattern SEMVER = Pattern.compile("(\\d+)\\.(\\d+)\\.(\\d+)");
    private static final Set<CullBoostConfig.Feature> SODIUM_GRAPH_FEATURES =
            EnumSet.of(CullBoostConfig.Feature.HIERARCHICAL_TERRAIN_CULLING,
                       CullBoostConfig.Feature.CHUNK_OCCLUSION_MASKS);

    private final boolean present;
    private final String version;
    private final boolean asyncGraphCulling;

    public SodiumCompatibility(boolean present, String version) {
        this.present = present;
        this.version = version == null ? "unknown" : version;
        this.asyncGraphCulling = present && isAtLeast(this.version, 0, 9, 0);
    }

    public static SodiumCompatibility detect() {
        Optional<ModContainer> container = FabricLoader.getInstance().getModContainer("sodium");
        if (container.isEmpty()) return new SodiumCompatibility(false, "not installed");
        return new SodiumCompatibility(true,
                container.get().getMetadata().getVersion().getFriendlyString());
    }

    public boolean isInstalled() { return present; }
    public String version() { return version; }
    public boolean hasAsyncGraphCulling() { return asyncGraphCulling; }

    public boolean isFeatureEnabled(CullBoostConfig config, CullBoostConfig.Feature feature) {
        if (!config.isFeatureEnabled(feature)) return false;
        return !(config.autoSodiumCompatibility && asyncGraphCulling
                && SODIUM_GRAPH_FEATURES.contains(feature));
    }

    public boolean delegates(CullBoostConfig.Feature feature, CullBoostConfig config) {
        return config.autoSodiumCompatibility && asyncGraphCulling
                && SODIUM_GRAPH_FEATURES.contains(feature);
    }

    public String summary(CullBoostConfig config) {
        if (!present) return "Sodium not detected";
        if (!config.autoSodiumCompatibility) return "Sodium " + version + " detected; automatic hand-off is disabled";
        if (asyncGraphCulling) return "Sodium " + version + ": async graph occlusion owns terrain graph culling";
        return "Sodium " + version + ": version predates the detected async graph-culling baseline";
    }

    private static boolean isAtLeast(String value, int major, int minor, int patch) {
        Matcher matcher = SEMVER.matcher(value);
        if (!matcher.find()) return false;
        int foundMajor = Integer.parseInt(matcher.group(1));
        int foundMinor = Integer.parseInt(matcher.group(2));
        int foundPatch = Integer.parseInt(matcher.group(3));
        if (foundMajor != major) return foundMajor > major;
        if (foundMinor != minor) return foundMinor > minor;
        return foundPatch >= patch;
    }
}
