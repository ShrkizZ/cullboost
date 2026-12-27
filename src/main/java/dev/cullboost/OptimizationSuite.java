package dev.cullboost;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * Conservative renderer-facing optimization utilities.
 * A version-pinned adapter must call these from valid build/render hooks.
 */
public final class OptimizationSuite {
    private OptimizationSuite() {}

    public enum RenderKind { ENTITY, BLOCK_ENTITY, PARTICLE, VEGETATION, CRITICAL }

    public record RenderCandidate(RenderKind kind, double distanceSquared, double projectedPixels,
                                  boolean inFrustum, boolean critical, long stableId) {
        public RenderCandidate {
            Objects.requireNonNull(kind);
            if (!Double.isFinite(distanceSquared) || distanceSquared < 0) distanceSquared = 0;
            if (!Double.isFinite(projectedPixels) || projectedPixels < 0) projectedPixels = 0;
        }
    }

    /** Critical candidates are never culled. Particle admission is handled by ParticleBudget. */
    public static boolean shouldRender(RenderCandidate c, double minProjectedPixels,
                                       double maxDistanceSquared, boolean budgetEnabled) {
        if (c.critical() || c.kind() == RenderKind.CRITICAL) return true;
        if (!c.inFrustum()) return false;
        if (!budgetEnabled || c.kind() == RenderKind.PARTICLE) return true;
        return c.projectedPixels() >= Math.max(0, minProjectedPixels)
                || c.distanceSquared() <= Math.max(0, maxDistanceSquared) * 0.04;
    }

    /** Per-frame particle admission budget. Critical particles bypass the budget. */
    public static final class ParticleBudget {
        private long frame = Long.MIN_VALUE;
        private int admitted;
        private int budget = 2048;

        public synchronized void beginFrame(long newFrame, int newBudget) {
            if (newFrame != frame) {
                frame = newFrame;
                admitted = 0;
                budget = Math.max(0, Math.min(100_000, newBudget));
            }
        }
        public synchronized boolean admit(boolean critical) {
            if (critical) return true;
            if (admitted >= budget) return false;
            admitted++;
            return true;
        }
        public synchronized int admittedThisFrame() { return admitted; }
    }

    /** Smallest legal unsigned index representation for a mesh's vertex count. */
    public static int indexBytes(int vertexCount) {
        if (vertexCount < 0) throw new IllegalArgumentException("vertexCount must be non-negative");
        return vertexCount <= 65_535 ? 2 : 4;
    }

    /** Stable opaque sort key. Never use to reorder translucent submissions. */
    public static long opaqueBatchKey(int renderLayer, int textureId, int vertexFormat) {
        return ((long) (renderLayer & 0xFFFF) << 48)
                | ((long) (textureId & 0xFFFFFF) << 24)
                | (vertexFormat & 0xFFFFFFL);
    }

    /** Bounded reusable heap byte-array pool; avoids unbounded direct-buffer retention. */
    public static final class ByteArrayPool {
        private final int maxEntries;
        private final int maxRetainedBytes;
        private final ArrayDeque<byte[]> free = new ArrayDeque<>();
        private int retainedBytes;

        public ByteArrayPool(int maxEntries, int maxRetainedBytes) {
            this.maxEntries = Math.max(0, maxEntries);
            this.maxRetainedBytes = Math.max(0, maxRetainedBytes);
        }
        public synchronized byte[] acquire(int minimumCapacity) {
            int required = Math.max(0, minimumCapacity);
            byte[] best = null;
            for (byte[] candidate : free) {
                if (candidate.length >= required && (best == null || candidate.length < best.length)) best = candidate;
            }
            if (best != null) {
                free.remove(best);
                retainedBytes -= best.length;
                return best;
            }
            return new byte[required];
        }
        public synchronized void release(byte[] buffer) {
            if (buffer == null || free.size() >= maxEntries || buffer.length > maxRetainedBytes - retainedBytes) return;
            free.addLast(buffer);
            retainedBytes += buffer.length;
        }
        public synchronized int retainedBytes() { return retainedBytes; }
    }

    /** Incremental update queue with six-neighbor invalidation and duplicate coalescing. */
    public static final class DirtySectionQueue {
        private final ConcurrentHashMap<TerrainCullingEngine.SectionId, Long> dirty = new ConcurrentHashMap<>();
        public void mark(TerrainCullingEngine.SectionId id, long revision) {
            dirty.merge(id, revision, Math::max);
            dirty.merge(id.offset(1, 0, 0), revision, Math::max);
            dirty.merge(id.offset(-1, 0, 0), revision, Math::max);
            dirty.merge(id.offset(0, 1, 0), revision, Math::max);
            dirty.merge(id.offset(0, -1, 0), revision, Math::max);
            dirty.merge(id.offset(0, 0, 1), revision, Math::max);
            dirty.merge(id.offset(0, 0, -1), revision, Math::max);
        }
        public Map<TerrainCullingEngine.SectionId, Long> drain(int maximum) {
            int limit = Math.max(0, maximum);
            Map<TerrainCullingEngine.SectionId, Long> batch = new LinkedHashMap<>();
            for (var entry : dirty.entrySet()) {
                if (batch.size() >= limit) break;
                if (dirty.remove(entry.getKey(), entry.getValue())) batch.put(entry.getKey(), entry.getValue());
            }
            return Map.copyOf(batch);
        }
        public int size() { return dirty.size(); }
    }

    /** Advisory only: never changes the player's render-distance setting itself. */
    public static int suggestedRenderDistance(int current, double cpuFrameMs,
                                              double gpuFrameMs, double targetFrameMs,
                                              int minimum, int maximum) {
        int safeMin = Math.max(2, minimum);
        int safeMax = Math.max(safeMin, maximum);
        int value = Math.max(safeMin, Math.min(safeMax, current));
        if (!positive(targetFrameMs) || !positive(cpuFrameMs) || !positive(gpuFrameMs)) return value;
        double bottleneck = Math.max(cpuFrameMs, gpuFrameMs);
        if (bottleneck > targetFrameMs * 1.20) return Math.max(safeMin, value - 1);
        if (bottleneck < targetFrameMs * 0.72) return Math.min(safeMax, value + 1);
        return value;
    }
    private static boolean positive(double v) { return Double.isFinite(v) && v > 0; }

    /** GPU backend SPI. Adapter owns the GL context and actual compute shader implementation. */
    public interface GpuVisibilityBackend {
        int openGlMajor();
        int openGlMinor();
        boolean isContextThread();
        boolean dispatch(float[] packedBounds, int[] packedMasks, int sectionCount, byte[] visibilityOut);
    }

    public static boolean tryGpuVisibility(CullBoostConfig config, GpuVisibilityBackend backend,
                                           float[] bounds, int[] masks, int count, byte[] output) {
        if (config == null || !config.gpuCompute || backend == null || !backend.isContextThread()) return false;
        int major = backend.openGlMajor(), minor = backend.openGlMinor();
        if (major < 4 || (major == 4 && minor < 3)) return false;
        if (count < 0 || bounds.length < count * 6 || masks.length < count || output.length < count) return false;
        try {
            return backend.dispatch(bounds, masks, count, output);
        } catch (RuntimeException | LinkageError failure) {
            System.err.println("[CullBoost] GPU backend failed; use conservative CPU fallback: " + failure);
            return false;
        }
    }

    /** Paired measurements flag regressions; no optimization is disabled without reliable attribution. */
    public static final class BenchmarkController {
        public record Result(String feature, double baselineMs, double optimizedMs,
                             int samples, boolean regression) {}
        private static final class Samples {
            final LongAdder baseNanos = new LongAdder();
            final LongAdder optimizedNanos = new LongAdder();
            final LongAdder count = new LongAdder();
        }
        private final Map<String, Samples> samples = new ConcurrentHashMap<>();
        public void record(String feature, long baselineNanos, long optimizedNanos) {
            if (feature == null || feature.isBlank() || baselineNanos <= 0 || optimizedNanos <= 0) return;
            Samples s = samples.computeIfAbsent(feature, ignored -> new Samples());
            s.baseNanos.add(baselineNanos);
            s.optimizedNanos.add(optimizedNanos);
            s.count.increment();
        }
        public List<Result> results() {
            List<Result> out = new ArrayList<>();
            for (var e : samples.entrySet()) {
                long n = e.getValue().count.sum();
                if (n == 0) continue;
                double base = e.getValue().baseNanos.sum() / (double) n / 1_000_000.0;
                double opt = e.getValue().optimizedNanos.sum() / (double) n / 1_000_000.0;
                out.add(new Result(e.getKey(), base, opt, (int) Math.min(Integer.MAX_VALUE, n), opt > base * 1.03));
            }
            out.sort(Comparator.comparing(Result::feature));
            return List.copyOf(out);
        }
        public void reset() { samples.clear(); }
    }

    /** Worker budget preserves at least one logical processor for the game/render thread. */
    public static int adaptiveWorkerBudget(int availableProcessors, double renderThreadMs,
                                           double targetFrameMs, int configuredMaximum) {
        int available = Math.max(1, availableProcessors);
        int cap = Math.max(1, Math.min(available, configuredMaximum <= 0 ? available : configuredMaximum));
        if (available == 1) return 1;
        if (!positive(renderThreadMs) || !positive(targetFrameMs)) return Math.max(1, cap - 1);
        if (renderThreadMs > targetFrameMs * 1.15) return 1;
        if (renderThreadMs > targetFrameMs * 0.90) return Math.max(1, cap / 2);
        return Math.max(1, Math.min(cap, available - 1));
    }
}
