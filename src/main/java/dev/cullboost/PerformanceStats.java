package dev.cullboost;

/**
 * Render-thread counters used by the optional diagnostics HUD.
 * These counters intentionally measure CullBoost work only; they are not
 * presented as CPU or GPU timings.
 */
public final class PerformanceStats {
    private static long queries;
    private static long cacheHits;
    private static long rays;
    private static long blockChecks;
    private static long culled;
    private static long budgetFallbacks;

    private static long lastFrameNanos;
    private static long fpsWindowStartNanos;
    private static int framesInWindow;
    private static double clientFps;
    private static double lastFrameMs;

    private PerformanceStats() {
    }

    public static void visibilityQuery() {
        queries++;
    }

    public static void cacheHit() {
        cacheHits++;
    }

    public static void rayCast() {
        rays++;
    }

    public static void blockCheck() {
        blockChecks++;
    }

    public static void culled() {
        culled++;
    }

    public static void budgetFallback() {
        budgetFallbacks++;
    }

    public static Snapshot finishFrame(int maxRays, int maxBlockChecks) {
        long now = System.nanoTime();
        if (lastFrameNanos != 0L) {
            long elapsed = Math.max(1L, now - lastFrameNanos);
            lastFrameMs = elapsed / 1_000_000.0;
        }
        lastFrameNanos = now;

        if (fpsWindowStartNanos == 0L) {
            fpsWindowStartNanos = now;
        }
        framesInWindow++;
        long windowElapsed = now - fpsWindowStartNanos;
        if (windowElapsed >= 1_000_000_000L) {
            clientFps = framesInWindow * 1_000_000_000.0 / windowElapsed;
            framesInWindow = 0;
            fpsWindowStartNanos = now;
        }

        Snapshot snapshot = new Snapshot(
                queries, cacheHits, rays, blockChecks, culled, budgetFallbacks,
                clientFps, lastFrameMs, maxRays, maxBlockChecks
        );

        queries = 0;
        cacheHits = 0;
        rays = 0;
        blockChecks = 0;
        culled = 0;
        budgetFallbacks = 0;
        return snapshot;
    }

    public record Snapshot(
            long queries,
            long cacheHits,
            long rays,
            long blockChecks,
            long culled,
            long budgetFallbacks,
            double clientFps,
            double lastFrameMs,
            int maxRays,
            int maxBlockChecks
    ) {
        public double cacheHitPercent() {
            return queries == 0 ? 0.0 : cacheHits * 100.0 / queries;
        }
    }
}
