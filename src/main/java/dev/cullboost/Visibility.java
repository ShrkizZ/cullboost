package dev.cullboost;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Conservative, render-thread-only occlusion checks.
 *
 * It deliberately fails open (renders the object) whenever its per-frame
 * work budget is exhausted. This prevents CullBoost from turning a busy
 * scene into additional CPU work or hiding gameplay-relevant visuals.
 */
public final class Visibility {
    private static final Long2LongOpenHashMap CACHE = new Long2LongOpenHashMap();
    private static final BlockPos.MutableBlockPos CURSOR = new BlockPos.MutableBlockPos();

    private static Level cachedLevel;
    private static int cachedCameraX = Integer.MIN_VALUE;
    private static int cachedCameraY = Integer.MIN_VALUE;
    private static int cachedCameraZ = Integer.MIN_VALUE;

    private static int raysUsedThisFrame;
    private static int blockChecksUsedThisFrame;

    private static final double[] EDGE_OFFSETS = {0.05, 0.95};

    static {
        CACHE.defaultReturnValue(0L);
    }

    private Visibility() {
    }

    /** Fast, single-centre ray path for small particle quads. */
    public static boolean isVisible(int x, int y, int z) {
        return isVisible(x, y, z, false);
    }

    /** Multi-point path for block entities that may extend outside their block. */
    public static boolean isVisibleWide(int x, int y, int z) {
        return isVisible(x, y, z, true);
    }

    private static boolean isVisible(int x, int y, int z, boolean wide) {
        PerformanceStats.visibilityQuery();

        if (!CullBoostConfig.enabled || !CullBoostConfig.visibilityCulling) {
            return true;
        }

        Minecraft minecraft = Minecraft.getInstance();
        Level level = minecraft.level;
        if (level == null) {
            return true;
        }

        Vec3 camera = minecraft.gameRenderer.mainCamera().position();
        double dx = x + 0.5 - camera.x;
        double dy = y + 0.5 - camera.y;
        double dz = z + 0.5 - camera.z;
        double distanceSquared = dx * dx + dy * dy + dz * dz;

        double alwaysShow = CullBoostConfig.alwaysShowDistance;
        double maxCheck = CullBoostConfig.maxCheckDistance;
        if (distanceSquared < alwaysShow * alwaysShow
                || distanceSquared > maxCheck * maxCheck) {
            return true;
        }

        int cameraX = (int) Math.floor(camera.x);
        int cameraY = (int) Math.floor(camera.y);
        int cameraZ = (int) Math.floor(camera.z);

        CURSOR.set(cameraX, cameraY, cameraZ);
        if (level.getBlockState(CURSOR).isSolidRender()) {
            return true;
        }

        if (level != cachedLevel
                || cameraX != cachedCameraX
                || cameraY != cachedCameraY
                || cameraZ != cachedCameraZ
                || CACHE.size() >= CullBoostConfig.maxCacheEntries) {
            CACHE.clear();
            cachedLevel = level;
            cachedCameraX = cameraX;
            cachedCameraY = cameraY;
            cachedCameraZ = cameraZ;
        }

        long key = BlockPos.asLong(x, y, z);
        long now = System.currentTimeMillis();
        long cached = CACHE.get(key);
        if (cached != 0L && (cached >>> 1) > now) {
            PerformanceStats.cacheHit();
            boolean visible = (cached & 1L) != 0L;
            if (!visible) PerformanceStats.culled();
            return visible;
        }

        boolean visible = trace(level, camera, x, y, z, wide);
        long expiry = now + CullBoostConfig.cacheTtlMs;
        CACHE.put(key, (expiry << 1) | (visible ? 1L : 0L));

        if (!visible) PerformanceStats.culled();
        return visible;
    }

    private static boolean trace(Level level, Vec3 camera, int x, int y, int z, boolean wide) {
        TraceResult centre = rayClear(level, camera, x + 0.5, y + 0.5, z + 0.5, x, y, z);
        if (centre != TraceResult.BLOCKED) {
            return true;
        }

        if (!wide) {
            return false;
        }

        for (double offsetX : EDGE_OFFSETS) {
            for (double offsetY : EDGE_OFFSETS) {
                for (double offsetZ : EDGE_OFFSETS) {
                    TraceResult edge = rayClear(level, camera,
                            x + offsetX, y + offsetY, z + offsetZ, x, y, z);
                    if (edge != TraceResult.BLOCKED) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    /**
     * Walks blocks along a ray. Glass and other non-solid-render blocks do
     * not occlude. BUDGET means "unknown", which callers treat as visible.
     */
    private static TraceResult rayClear(Level level, Vec3 from,
                                        double targetX, double targetY, double targetZ,
                                        int endX, int endY, int endZ) {
        if (raysUsedThisFrame >= CullBoostConfig.maxRaysPerFrame) {
            PerformanceStats.budgetFallback();
            return TraceResult.BUDGET;
        }

        raysUsedThisFrame++;
        PerformanceStats.rayCast();

        double dx = targetX - from.x;
        double dy = targetY - from.y;
        double dz = targetZ - from.z;

        int x = (int) Math.floor(from.x);
        int y = (int) Math.floor(from.y);
        int z = (int) Math.floor(from.z);

        int stepX = dx > 0 ? 1 : -1;
        int stepY = dy > 0 ? 1 : -1;
        int stepZ = dz > 0 ? 1 : -1;

        double deltaX = dx == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / dx);
        double deltaY = dy == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / dy);
        double deltaZ = dz == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / dz);

        double maxX = dx == 0 ? Double.POSITIVE_INFINITY
                : (dx > 0 ? x + 1 - from.x : from.x - x) * deltaX;
        double maxY = dy == 0 ? Double.POSITIVE_INFINITY
                : (dy > 0 ? y + 1 - from.y : from.y - y) * deltaY;
        double maxZ = dz == 0 ? Double.POSITIVE_INFINITY
                : (dz > 0 ? z + 1 - from.z : from.z - z) * deltaZ;

        while (Math.min(maxX, Math.min(maxY, maxZ)) <= 1.0) {
            if (blockChecksUsedThisFrame >= CullBoostConfig.maxBlockChecksPerFrame) {
                PerformanceStats.budgetFallback();
                return TraceResult.BUDGET;
            }

            if (maxX < maxY && maxX < maxZ) {
                x += stepX;
                maxX += deltaX;
            } else if (maxY < maxZ) {
                y += stepY;
                maxY += deltaY;
            } else {
                z += stepZ;
                maxZ += deltaZ;
            }

            if (x == endX && y == endY && z == endZ) {
                return TraceResult.CLEAR;
            }

            blockChecksUsedThisFrame++;
            PerformanceStats.blockCheck();
            if (level.getBlockState(CURSOR.set(x, y, z)).isSolidRender()) {
                return TraceResult.BLOCKED;
            }
        }

        return TraceResult.CLEAR;
    }

    /**
     * Called once by the always-registered HUD element at the end of each
     * rendered frame, even when the diagnostics overlay is hidden.
     */
    public static PerformanceStats.Snapshot finishFrame() {
        PerformanceStats.Snapshot snapshot = PerformanceStats.finishFrame(
                CullBoostConfig.maxRaysPerFrame,
                CullBoostConfig.maxBlockChecksPerFrame
        );
        raysUsedThisFrame = 0;
        blockChecksUsedThisFrame = 0;
        return snapshot;
    }

    private enum TraceResult {
        CLEAR,
        BLOCKED,
        BUDGET
    }
}
