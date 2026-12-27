package dev.cullboost;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Renderer-fed chunk integrity watchdog. Adapters provide immutable diagnostics from the
 * render-thread-owned chunk meshes; repairs are requested through the adapter on its client thread.
 */
public final class ChunkHealthWatchdog {
    public enum Fault {
        MISSING_MESH,
        EMPTY_MESH_FOR_NONEMPTY_SECTION,
        STALE_MESH_REVISION,
        INVALID_INDICES,
        NON_FINITE_VERTICES,
        RENDERER_REPORTED_VISUAL_MISMATCH
    }

    public record ChunkDiagnostic(
            TerrainCullingEngine.SectionId section,
            long geometryRevision,
            long meshRevision,
            boolean hasRenderableContent,
            boolean meshPresent,
            int vertexCount,
            int indexCount,
            int invalidIndexCount,
            int nonFiniteVertexCount,
            boolean rendererReportedVisualMismatch) {
        public ChunkDiagnostic {
            if (section == null) throw new IllegalArgumentException("section is required");
            if (vertexCount < 0 || indexCount < 0 || invalidIndexCount < 0 || nonFiniteVertexCount < 0) {
                throw new IllegalArgumentException("diagnostic counts cannot be negative");
            }
        }
    }

    public interface Adapter {
        /** Return an immutable snapshot in a stable order; do not mutate renderer objects off-thread. */
        List<ChunkDiagnostic> snapshotLoadedChunks();
        /** Schedule a targeted rebuild of this section on the renderer's owning thread. */
        void requestChunkRebuild(TerrainCullingEngine.SectionId section, Set<Fault> faults);
        /** Request an F3+A-equivalent all-loaded-chunks rebuild. This is only used as a last resort. */
        void requestFullChunkReload();
    }

    public record Snapshot(int loadedSections, int scannedSections, int faultySections,
                           long targetedRebuilds, long fullReloads, int cursor) {}

    private final CullBoostConfig config;
    private final Map<TerrainCullingEngine.SectionId, Integer> repairAttempts = new HashMap<>();
    private final Map<TerrainCullingEngine.SectionId, Long> lastRepairNanos = new HashMap<>();
    private final Set<TerrainCullingEngine.SectionId> escalated = new HashSet<>();

    private int cursor;
    private long nextScanNanos;
    private long lastFullReloadNanos;
    private long targetedRebuilds;
    private long fullReloads;
    private Snapshot lastSnapshot = new Snapshot(0, 0, 0, 0, 0, 0);

    public ChunkHealthWatchdog(CullBoostConfig config) {
        this.config = config;
    }

    /**
     * Call once per client tick from a renderer adapter. Work is sliced across ticks, so the
     * watchdog eventually visits every loaded section without synchronously scanning the whole world.
     */
    public synchronized Snapshot tick(Adapter adapter, long nowNanos) {
        if (!config.isFeatureEnabled(CullBoostConfig.Feature.CHUNK_HEALTH_WATCHDOG)) return lastSnapshot;
        if (nowNanos < nextScanNanos) return lastSnapshot;
        nextScanNanos = nowNanos + config.scanIntervalMs * 1_000_000L;

        final List<ChunkDiagnostic> loaded;
        try {
            loaded = new ArrayList<>(adapter.snapshotLoadedChunks());
        } catch (RuntimeException e) {
            System.err.println("[CullBoost] Chunk diagnostic snapshot failed: " + e.getMessage());
            return lastSnapshot;
        }
        loaded.sort(Comparator.comparingInt((ChunkDiagnostic d) -> d.section().x())
                .thenComparingInt(d -> d.section().z())
                .thenComparingInt(d -> d.section().y()));

        if (loaded.isEmpty()) {
            cursor = 0;
            lastSnapshot = new Snapshot(0, 0, 0, targetedRebuilds, fullReloads, 0);
            return lastSnapshot;
        }
        if (cursor >= loaded.size()) cursor = 0;

        int budget = Math.min(config.chunksPerScan, loaded.size());
        int scanned = 0;
        int faulty = 0;
        long cooldown = config.repairCooldownSeconds * 1_000_000_000L;

        while (scanned < budget) {
            ChunkDiagnostic diagnostic = loaded.get(cursor);
            cursor = (cursor + 1) % loaded.size();
            scanned++;

            Set<Fault> faults = inspect(diagnostic);
            if (faults.isEmpty()) {
                repairAttempts.remove(diagnostic.section());
                lastRepairNanos.remove(diagnostic.section());
                escalated.remove(diagnostic.section());
                continue;
            }
            faulty++;

            if (!config.autoRepairChunks) continue;
            long previousRepair = lastRepairNanos.getOrDefault(diagnostic.section(), Long.MIN_VALUE);
            if (previousRepair != Long.MIN_VALUE && nowNanos - previousRepair < cooldown) continue;

            int attempts = repairAttempts.getOrDefault(diagnostic.section(), 0);
            if (attempts < config.maxRepairAttempts) {
                try {
                    adapter.requestChunkRebuild(diagnostic.section(), Set.copyOf(faults));
                    repairAttempts.put(diagnostic.section(), attempts + 1);
                    lastRepairNanos.put(diagnostic.section(), nowNanos);
                    targetedRebuilds++;
                } catch (RuntimeException e) {
                    System.err.println("[CullBoost] Could not request chunk rebuild: " + e.getMessage());
                }
            } else if (config.fullReloadFallback && !escalated.contains(diagnostic.section())) {
                long globalCooldown = config.fullReloadCooldownSeconds * 1_000_000_000L;
                if (lastFullReloadNanos == 0 || nowNanos - lastFullReloadNanos >= globalCooldown) {
                    try {
                        adapter.requestFullChunkReload();
                        escalated.add(diagnostic.section());
                        lastFullReloadNanos = nowNanos;
                        fullReloads++;
                        repairAttempts.clear();
                        lastRepairNanos.clear();
                        escalated.clear();
                    } catch (RuntimeException e) {
                        System.err.println("[CullBoost] Could not request full chunk reload: " + e.getMessage());
                    }
                }
            }
        }

        lastSnapshot = new Snapshot(loaded.size(), scanned, faulty, targetedRebuilds, fullReloads, cursor);
        return lastSnapshot;
    }

    public static Set<Fault> inspect(ChunkDiagnostic d) {
        EnumSet<Fault> faults = EnumSet.noneOf(Fault.class);
        if (d.hasRenderableContent() && !d.meshPresent()) faults.add(Fault.MISSING_MESH);
        if (d.hasRenderableContent() && d.meshPresent() && (d.vertexCount() == 0 || d.indexCount() == 0)) {
            faults.add(Fault.EMPTY_MESH_FOR_NONEMPTY_SECTION);
        }
        if (d.hasRenderableContent() && d.meshRevision() < d.geometryRevision()) {
            faults.add(Fault.STALE_MESH_REVISION);
        }
        if (d.invalidIndexCount() > 0) faults.add(Fault.INVALID_INDICES);
        if (d.nonFiniteVertexCount() > 0) faults.add(Fault.NON_FINITE_VERTICES);
        if (d.rendererReportedVisualMismatch()) faults.add(Fault.RENDERER_REPORTED_VISUAL_MISMATCH);
        return Set.copyOf(faults);
    }

    public synchronized Snapshot snapshot() {
        return lastSnapshot;
    }
}
