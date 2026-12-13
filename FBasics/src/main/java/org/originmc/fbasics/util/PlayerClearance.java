/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.util;

import org.bukkit.Location;
import org.bukkit.World;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.List;

public final class PlayerClearance {

    private static final double PLAYER_RADIUS = 0.3;
    private static final double PLAYER_HEIGHT = 1.8;
    private static final double WORLD_LIMIT = 30_000_000;
    private static final LegacyCollision LEGACY_COLLISION = LegacyCollision.load();

    private PlayerClearance() { }

    public static boolean isClear(Location location) {
        World world = location.getWorld();
        double x = location.getX();
        double y = location.getY();
        double z = location.getZ();
        if (world == null || !(y >= 0 && y <= world.getMaxHeight())
                || !(Math.abs(x) + PLAYER_RADIUS < WORLD_LIMIT && Math.abs(z) + PLAYER_RADIUS < WORLD_LIMIT)) {
            return false;
        }

        int minX = (int) Math.floor(x - PLAYER_RADIUS);
        int maxX = (int) Math.ceil(x + PLAYER_RADIUS) - 1;
        int minZ = (int) Math.floor(z - PLAYER_RADIUS);
        int maxZ = (int) Math.ceil(z + PLAYER_RADIUS) - 1;
        boolean chunksLoaded = true;
        for (int chunkX = minX >> 4; chunkX <= (maxX >> 4); chunkX++) {
            for (int chunkZ = minZ >> 4; chunkZ <= (maxZ >> 4); chunkZ++) {
                chunksLoaded &= world.isChunkLoaded(chunkX, chunkZ);
            }
        }

        if (chunksLoaded && LEGACY_COLLISION != null) {
            Boolean clear = LEGACY_COLLISION.isClear(world, x, y, z);
            if (clear != null) return clear;
        }

        // The native query skips unloaded columns. Use Bukkit's block access instead of treating those as air.
        int maxY = Math.min(world.getMaxHeight(), (int) Math.ceil(y + PLAYER_HEIGHT));
        for (int blockX = minX; blockX <= maxX; blockX++) {
            for (int blockZ = minZ; blockZ <= maxZ; blockZ++) {
                for (int blockY = (int) Math.floor(y); blockY < maxY; blockY++) {
                    if (world.getBlockAt(blockX, blockY, blockZ).getType().isSolid()) return false;
                }
            }
        }
        return true;
    }

    // Bukkit 1.8.8 does not expose collision boxes. This optional adapter uses the server's block-only query.
    private static final class LegacyCollision {

        private final Method worldHandle;
        private final Constructor<?> boundingBox;
        private final Method blockCollisions;

        private LegacyCollision(Method worldHandle, Constructor<?> boundingBox, Method blockCollisions) {
            this.worldHandle = worldHandle;
            this.boundingBox = boundingBox;
            this.blockCollisions = blockCollisions;
        }

        private static LegacyCollision load() {
            try {
                Class<?> craftWorld = Class.forName("org.bukkit.craftbukkit.v1_8_R3.CraftWorld");
                Class<?> box = Class.forName("net.minecraft.server.v1_8_R3.AxisAlignedBB");
                Class<?> world = Class.forName("net.minecraft.server.v1_8_R3.World");
                return new LegacyCollision(craftWorld.getMethod("getHandle"),
                        box.getConstructor(double.class, double.class, double.class, double.class, double.class, double.class),
                        world.getMethod("a", box));
            } catch (ReflectiveOperationException | LinkageError unavailable) {
                return null;
            }
        }

        private Boolean isClear(World world, double x, double y, double z) {
            if (!worldHandle.getDeclaringClass().isInstance(world)) return null;
            try {
                Object bounds = boundingBox.newInstance(x - PLAYER_RADIUS, y, z - PLAYER_RADIUS,
                        x + PLAYER_RADIUS, y + PLAYER_HEIGHT, z + PLAYER_RADIUS);
                return ((List<?>) blockCollisions.invoke(worldHandle.invoke(world), bounds)).isEmpty();
            } catch (ReflectiveOperationException | LinkageError unavailable) {
                return null;
            }
        }
    }
}
