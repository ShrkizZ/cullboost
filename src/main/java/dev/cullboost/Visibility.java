package dev.cullboost;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** "Is this block space hidden behind solid blocks?" Render thread only. */
public final class Visibility {
    private static final long CACHE_MS = 100;     // how often a spot is re-checked
    private static final double ALWAYS_SHOW = 8;  // never cull closer than this
    private static final double MAX_CHECK = 96;   // don't spend rays beyond this

    private static final Long2LongOpenHashMap CACHE = new Long2LongOpenHashMap();
    private static final BlockPos.MutableBlockPos CURSOR = new BlockPos.MutableBlockPos();
    private static final double[] EDGE = {0.05, 0.95};
    private static Level cachedLevel;

    public static boolean isVisible(int x, int y, int z) {
        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        if (level == null) return true;

        Vec3 cam = mc.gameRenderer.mainCamera().position();
        double dx = x + 0.5 - cam.x, dy = y + 0.5 - cam.y, dz = z + 0.5 - cam.z;
        double distSq = dx * dx + dy * dy + dz * dz;
        if (distSq < ALWAYS_SHOW * ALWAYS_SHOW || distSq > MAX_CHECK * MAX_CHECK) return true;

        // Spectator inside a wall: show everything.
        CURSOR.set((int) Math.floor(cam.x), (int) Math.floor(cam.y), (int) Math.floor(cam.z));
        if (level.getBlockState(CURSOR).isSolidRender()) return true;

        if (level != cachedLevel || CACHE.size() > 16384) {
            CACHE.clear();
            cachedLevel = level;
        }

        long key = BlockPos.asLong(x, y, z);
        long now = System.currentTimeMillis();
        long entry = CACHE.get(key); // (expiry << 1) | visible
        if ((entry >> 1) > now) return (entry & 1) == 1;

        boolean visible = trace(level, cam, x, y, z);
        CACHE.put(key, ((now + CACHE_MS) << 1) | (visible ? 1 : 0));
        return visible;
    }

    private static boolean trace(Level level, Vec3 cam, int x, int y, int z) {
        if (rayClear(level, cam, x + 0.5, y + 0.5, z + 0.5, x, y, z)) return true;
        for (double ox : EDGE)
            for (double oy : EDGE)
                for (double oz : EDGE)
                    if (rayClear(level, cam, x + ox, y + oy, z + oz, x, y, z)) return true;
        return false;
    }

    /** Walks every block the line passes through; glass and other see-through blocks don't count. */
    private static boolean rayClear(Level level, Vec3 from, double tx, double ty, double tz,
                                    int endX, int endY, int endZ) {
        double dx = tx - from.x, dy = ty - from.y, dz = tz - from.z;
        int x = (int) Math.floor(from.x), y = (int) Math.floor(from.y), z = (int) Math.floor(from.z);
        int sx = dx > 0 ? 1 : -1, sy = dy > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
        double stepX = dx == 0 ? Double.POSITIVE_INFINITY : Math.abs(1 / dx);
        double stepY = dy == 0 ? Double.POSITIVE_INFINITY : Math.abs(1 / dy);
        double stepZ = dz == 0 ? Double.POSITIVE_INFINITY : Math.abs(1 / dz);
        double nextX = dx == 0 ? Double.POSITIVE_INFINITY : (dx > 0 ? x + 1 - from.x : from.x - x) * stepX;
        double nextY = dy == 0 ? Double.POSITIVE_INFINITY : (dy > 0 ? y + 1 - from.y : from.y - y) * stepY;
        double nextZ = dz == 0 ? Double.POSITIVE_INFINITY : (dz > 0 ? z + 1 - from.z : from.z - z) * stepZ;

        while (Math.min(nextX, Math.min(nextY, nextZ)) <= 1) {
            if (nextX < nextY && nextX < nextZ) { x += sx; nextX += stepX; }
            else if (nextY < nextZ)             { y += sy; nextY += stepY; }
            else                                { z += sz; nextZ += stepZ; }

            if (x == endX && y == endY && z == endZ) return true;
            if (level.getBlockState(CURSOR.set(x, y, z)).isSolidRender()) return false;
        }
        return true;
    }
}
