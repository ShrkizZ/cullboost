package dev.cullboost;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;
import java.util.Map;

/** Vanilla screen exposed through Mod Menu's config-screen API. */
public final class CullBoostConfigScreen extends Screen {
    private final Screen parent;
    private final int page;
    private final CullBoostConfig config = CullBoostClient.config();
    private final SodiumCompatibility sodium = CullBoostClient.sodiumCompatibility();

    private static final Map<String, String> TOOLTIP_TEXT = Map.ofEntries(
            Map.entry("CullBoost enabled", "Master switch for all CullBoost features. Turn this off to disable the mod's processing."),
            Map.entry("Adaptive culling", "Adjusts culling aggressiveness gradually using measured frame time. It does not change Minecraft's graphics settings."),
            Map.entry("Debug overlay data", "Enables collection of diagnostic counters for visibility decisions and chunk recovery. It may add a small amount of CPU overhead."),
            Map.entry("Auto Sodium compatibility", "When an installed Sodium version owns equivalent terrain-graph work, CullBoost skips its duplicate implementation instead of changing Sodium's own settings."),
            Map.entry("Culling strength", "Sets the starting aggressiveness for proven-occluded terrain. Weak or uncertain visibility evidence is always rendered."),
            Map.entry("Target frame time", "Frame-time budget used by adaptive culling. Lower values target higher frame rates but may make culling more aggressive."),
            Map.entry("Hierarchical terrain culling", "Uses a bounding-volume hierarchy to reject groups of terrain sections before testing them individually. Requires a renderer adapter to affect in-game drawing."),
            Map.entry("Chunk occlusion masks", "Uses six directional connectivity bits to avoid traversing sections that cannot connect through an open face. Sodium may own equivalent work."),
            Map.entry("Temporal visibility cache", "Reuses recent visibility results only while geometry revisions and cache age remain valid. Dirty sections are never hidden using stale results."),
            Map.entry("Predictive visibility hints", "Stores groundwork for camera-motion-aware visibility scheduling. Predictions must never hide terrain without current-frame proof."),
            Map.entry("Vegetation groups", "Groups vegetation-only sections into coarse spatial buckets so a renderer adapter can process them together."),
            Map.entry("Cave portal visibility", "Tracks verified openings between cave sections. Connections must be supplied by a renderer adapter; unverified openings are not assumed."),
            Map.entry("Chunk health watchdog", "Checks renderer-supplied section diagnostics in small batches. It cannot detect arbitrary screen glitches without renderer integration."),
            Map.entry("Automatically repair chunks", "Requests a targeted section rebuild when the renderer reports a supported mesh fault. A live renderer adapter is required."),
            Map.entry("F3+A full-reload fallback", "Allows a throttled all-chunks reload after repeated targeted repair failures. This can cause a temporary hitch."),
            Map.entry("Scan interval (ms)", "Time between watchdog scan batches. A shorter interval detects reported faults sooner but uses more CPU."),
            Map.entry("Chunks checked per scan", "Maximum number of loaded sections inspected in one watchdog batch. Larger batches finish scans sooner but can increase tick-time spikes."),
            Map.entry("Repair cooldown (s)", "Minimum delay before requesting another targeted repair for the same section. Prevents repeated rebuild loops."),
            Map.entry("Repairs before full reload", "Number of failed targeted repair attempts before the optional all-chunks reload fallback is considered."),
            Map.entry("Full reload cooldown (s)", "Global minimum delay between all-chunks reload requests. Increase this to reduce the chance of repeated large hitches."),
            Map.entry("Auto hand-off", "Automatically avoids duplicating terrain-graph culling already handled by a compatible Sodium version. It preserves your saved CullBoost preferences."),
            Map.entry("CullBoost worker threads", "Controls the worker pool used by CullBoost's parallel hierarchy builds. ALL uses every logical processor reported to the JVM; this does not rewrite Minecraft's own thread pools. Restart Minecraft after changing."),
            Map.entry("Restore defaults", "Restores all CullBoost settings to their default values and saves them."),
            Map.entry("General", "Master switch, adaptive behaviour, debug counters and frame-time target."),
            Map.entry("Terrain", "Terrain visibility and spatial grouping options."),
            Map.entry("Recovery", "Chunk mesh diagnostics, repair attempts and full-reload safety limits."),
            Map.entry("System & Sodium", "CullBoost worker-pool size and Sodium feature ownership."),
            Map.entry("Entity render budget", "Skips only non-critical entities that are outside the frustum or below a projected-size threshold. Renderer integration is required."),
            Map.entry("Particle budget", "Provides a per-frame particle admission budget. Critical gameplay particles must bypass it."),
            Map.entry("Dynamic render distance", "Calculates a suggested render-distance adjustment from measured frame time; it does not silently change video settings."),
            Map.entry("Compact mesh hints", "Exposes safe index-width and mesh-size decisions for a renderer adapter. It does not rewrite Sodium meshes."),
            Map.entry("Incremental mesh updates", "Tracks dirty sections so an adapter can rebuild only affected geometry and neighbors."),
            Map.entry("Draw-call batching", "Provides stable material/state sort keys for compatible opaque submissions; translucent order must be preserved."),
            Map.entry("Automatic benchmark", "Compares before/after frame-time samples and flags regressions. A renderer profiler must supply valid measurements."),
            Map.entry("GPU compute visibility", "Requests GPU visibility work only through a registered backend with OpenGL 4.3+ support. Otherwise CPU fallback remains active."),
            Map.entry("Performance", "Entity/particle budgets, render-distance guidance, mesh utilities, batching, benchmarking and optional GPU visibility."),
            Map.entry("Done", "Save the current settings and return to the previous screen.")
    );

    public CullBoostConfigScreen(Screen parent) {
        this(parent, 0);
    }

    private CullBoostConfigScreen(Screen parent, int page) {
        super(Component.literal("CullBoost Settings"));
        this.parent = parent;
        this.page = page;
    }

    @Override
    protected void init() {
        int left = this.width / 2 - 190;
        int right = this.width / 2 + 5;
        int top = 52;
        int row = 28;

        switch (page) {
            case 0 -> {
                toggle("CullBoost enabled", () -> config.enabled, v -> config.enabled = v, left, top);
                toggle("Adaptive culling", () -> config.adaptiveCulling, v -> config.adaptiveCulling = v, right, top);
                toggle("Debug overlay data", () -> config.debugOverlay, v -> config.debugOverlay = v, left, top + row);
                toggle("Auto Sodium compatibility", () -> config.autoSodiumCompatibility,
                        v -> config.autoSodiumCompatibility = v, right, top + row);
                cycle("Culling strength", new double[]{0.25, 0.50, 0.65, 0.80, 1.00},
                        config.initialCullingStrength, v -> config.initialCullingStrength = v, left, top + row * 2);
                cycle("Target frame time", new int[]{8, 11, 17, 22, 33}, config.targetFrameTimeMs,
                        v -> config.targetFrameTimeMs = v, right, top + row * 2);
            }
            case 1 -> {
                toggle("Hierarchical terrain culling", () -> config.hierarchicalCulling, v -> config.hierarchicalCulling = v, left, top);
                toggle("Chunk occlusion masks", () -> config.chunkOcclusionMasks, v -> config.chunkOcclusionMasks = v, right, top);
                toggle("Temporal visibility cache", () -> config.temporalCulling, v -> config.temporalCulling = v, left, top + row);
                toggle("Predictive visibility hints", () -> config.predictiveOcclusion, v -> config.predictiveOcclusion = v, right, top + row);
                toggle("Vegetation groups", () -> config.vegetationGrouping, v -> config.vegetationGrouping = v, left, top + row * 2);
                toggle("Cave portal visibility", () -> config.cavePortalVisibility, v -> config.cavePortalVisibility = v, right, top + row * 2);
            }
            case 2 -> {
                toggle("Chunk health watchdog", () -> config.healthWatchdog, v -> config.healthWatchdog = v, left, top);
                toggle("Automatically repair chunks", () -> config.autoRepairChunks, v -> config.autoRepairChunks = v, right, top);
                toggle("F3+A full-reload fallback", () -> config.fullReloadFallback, v -> config.fullReloadFallback = v, left, top + row);
                cycle("Scan interval (ms)", new int[]{250, 500, 1000, 2000, 5000},
                        config.scanIntervalMs, v -> config.scanIntervalMs = v, right, top + row);
                cycle("Chunks checked per scan", new int[]{8, 16, 32, 64, 128, 256},
                        config.chunksPerScan, v -> config.chunksPerScan = v, left, top + row * 2);
                cycle("Repair cooldown (s)", new int[]{2, 5, 10, 20, 30, 60},
                        config.repairCooldownSeconds, v -> config.repairCooldownSeconds = v, right, top + row * 2);
                cycle("Repairs before full reload", new int[]{1, 2, 3, 4, 5},
                        config.maxRepairAttempts, v -> config.maxRepairAttempts = v, left, top + row * 3);
                cycle("Full reload cooldown (s)", new int[]{15, 30, 60, 120, 300},
                        config.fullReloadCooldownSeconds, v -> config.fullReloadCooldownSeconds = v, right, top + row * 3);
            }
            case 3 -> {
                addButton("Auto hand-off: " + (config.autoSodiumCompatibility ? "ON" : "OFF"),
                        left, top, () -> {
                            config.autoSodiumCompatibility = !config.autoSodiumCompatibility;
                            saveAndRefresh();
                        });
                addButton("Restore defaults", right, top, this::restoreDefaults);
                workerThreads(left, right, top + row);
            }
            case 4 -> {
                toggle("Entity render budget", () -> config.entityBudget, v -> config.entityBudget = v, left, top);
                toggle("Particle budget", () -> config.particleBudget, v -> config.particleBudget = v, right, top);
                toggle("Dynamic render distance", () -> config.dynamicRenderDistance, v -> config.dynamicRenderDistance = v, left, top + row);
                toggle("Compact mesh hints", () -> config.compactMeshHints, v -> config.compactMeshHints = v, right, top + row);
                toggle("Incremental mesh updates", () -> config.incrementalUpdates, v -> config.incrementalUpdates = v, left, top + row * 2);
                toggle("Draw-call batching", () -> config.drawBatching, v -> config.drawBatching = v, right, top + row * 2);
                toggle("Automatic benchmark", () -> config.autoBenchmark, v -> config.autoBenchmark = v, left, top + row * 3);
                toggle("GPU compute visibility", () -> config.gpuCompute, v -> config.gpuCompute = v, right, top + row * 3);
            }
            default -> { }
        }

        addNavButton("General", left, this.height - 54, () -> openPage(0));
        addNavButton("Terrain", left + 76, this.height - 54, () -> openPage(1));
        addNavButton("Recovery", left + 152, this.height - 54, () -> openPage(2));
        addNavButton("Sodium", left + 228, this.height - 54, () -> openPage(3));
        addNavButton("Perf", left + 304, this.height - 54, () -> openPage(4));
        addButton("Done", this.width / 2 - 75, this.height - 26, this::closeAndSave);
    }

    private void toggle(String label, java.util.function.BooleanSupplier getter,
                        Consumer<Boolean> setter, int x, int y) {
        addButton(label + ": " + (getter.getAsBoolean() ? "ON" : "OFF"), x, y, () -> {
            setter.accept(!getter.getAsBoolean());
            saveAndRefresh();
        });
    }

    private void cycle(String label, int[] values, int current, Consumer<Integer> setter, int x, int y) {
        addButton(label + ": " + current, x, y, () -> {
            int index = 0;
            for (int i = 0; i < values.length; i++) if (values[i] == current) index = i;
            setter.accept(values[(index + 1) % values.length]);
            saveAndRefresh();
        });
    }

    private void cycle(String label, double[] values, double current, Consumer<Double> setter, int x, int y) {
        addButton(label + ": " + String.format(java.util.Locale.ROOT, "%.2f", current), x, y, () -> {
            int index = 0;
            for (int i = 0; i < values.length; i++) if (Math.abs(values[i] - current) < 0.001) index = i;
            setter.accept(values[(index + 1) % values.length]);
            saveAndRefresh();
        });
    }

    private void workerThreads(int left, int right, int y) {
        int[] values = {0, 1, 2, 4, 6, 8, 12, 16, 24, 32};
        int current = config.workerThreads;
        String display = current == 0 ? "ALL (" + Runtime.getRuntime().availableProcessors() + ")" : Integer.toString(current);
        addButton("CullBoost worker threads: " + display, right, y, () -> {
            int index = 0;
            for (int i = 0; i < values.length; i++) if (values[i] == current) index = i;
            config.workerThreads = values[(index + 1) % values.length];
            saveAndRefresh();
        });
    }

    private String tooltipText(String label) {
        int separator = label.indexOf(": ");
        String key = separator >= 0 ? label.substring(0, separator) : label;
        return TOOLTIP_TEXT.getOrDefault(key, "CullBoost setting. Hover over this control for details.");
    }

    private void addButton(String label, int x, int y, Runnable action) {
        this.addRenderableWidget(Button.builder(Component.literal(label), button -> action.run())
                .tooltip(Tooltip.create(Component.literal(tooltipText(label))))
                .bounds(x, y, 185, 20).build());
    }

    private void addNavButton(String label, int x, int y, Runnable action) {
        this.addRenderableWidget(Button.builder(Component.literal(label), button -> action.run())
                .tooltip(Tooltip.create(Component.literal(tooltipText(label))))
                .bounds(x, y, 70, 20).build());
    }

    private void openPage(int target) {
        this.minecraft.gui.setScreen(new CullBoostConfigScreen(parent, target));
    }

    private void saveAndRefresh() {
        config.save();
        CullBoostClient.engine().resetCullingStrength(config.initialCullingStrength);
        this.minecraft.gui.setScreen(new CullBoostConfigScreen(parent, page));
    }

    private void restoreDefaults() {
        config.enabled = true;
        config.hierarchicalCulling = true;
        config.chunkOcclusionMasks = true;
        config.temporalCulling = true;
        config.predictiveOcclusion = true;
        config.vegetationGrouping = true;
        config.cavePortalVisibility = true;
        config.adaptiveCulling = true;
        config.healthWatchdog = true;
        config.autoRepairChunks = true;
        config.fullReloadFallback = true;
        config.autoSodiumCompatibility = true;
        config.debugOverlay = false;
        config.entityBudget = true;
        config.particleBudget = true;
        config.dynamicRenderDistance = true;
        config.compactMeshHints = true;
        config.incrementalUpdates = true;
        config.drawBatching = true;
        config.autoBenchmark = true;
        config.gpuCompute = true;
        config.workerThreads = 0;
        config.scanIntervalMs = 1000;
        config.chunksPerScan = 32;
        config.repairCooldownSeconds = 10;
        config.maxRepairAttempts = 2;
        config.fullReloadCooldownSeconds = 60;
        config.targetFrameTimeMs = 17;
        config.initialCullingStrength = 0.65;
        saveAndRefresh();
    }

    private void closeAndSave() {
        config.save();
        CullBoostClient.engine().resetCullingStrength(config.initialCullingStrength);
        this.minecraft.gui.setScreen(parent);
    }

    @Override
    public void onClose() {
        closeAndSave();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(this.font, "CullBoost Settings", this.width / 2, 18, 0xFFFFFF);
        String[] pages = {"General", "Terrain", "Chunk recovery", "System & Sodium", "Performance"};
        graphics.centeredText(this.font, pages[page], this.width / 2, 34, 0xA0D8FF);
        if (page == 3) {
            graphics.centeredText(this.font, sodium.summary(config), this.width / 2,
                    138, sodium.isInstalled() ? 0xA0E0A0 : 0xBBBBBB);
            graphics.centeredText(this.font, "GPU compute offload is disabled until a live renderer adapter exists.",
                    this.width / 2, 154, 0xBBBBBB);
            graphics.centeredText(this.font, "Sodium's private settings are never modified.",
                    this.width / 2, 170, 0xBBBBBB);
        }
        if (page == 2) {
            graphics.centeredText(this.font, "Checks renderer-reported mesh faults; repairs are throttled.",
                    this.width / 2, this.height - 72, 0xBBBBBB);
        }
        if (page == 4) {
            graphics.centeredText(this.font, "Renderer-dependent features need a compatible adapter.", this.width / 2, this.height - 72, 0xBBBBBB);
            graphics.centeredText(this.font, "GPU compute requires OpenGL 4.3+ and a GPU backend.", this.width / 2, this.height - 60, 0xBBBBBB);
        }
    }
}
