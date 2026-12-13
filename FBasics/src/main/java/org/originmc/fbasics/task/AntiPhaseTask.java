/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.task;

import lombok.Data;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.originmc.fbasics.FBasics;
import org.originmc.fbasics.Perm;
import org.originmc.fbasics.entity.Tile;
import org.originmc.fbasics.entity.User;
import org.originmc.fbasics.util.MaterialUtils;
import org.originmc.fbasics.util.PathUtils;

import java.util.UUID;

@Data
public final class AntiPhaseTask implements Runnable {

    private final FBasics plugin;

    public void resetTracking() {
        for (User user : plugin.getUsers().values()) {
            user.clearMovementTracking();
        }
    }

    @Override
    public void run() {
        // Iterate through every player.
        for (Player player : Bukkit.getOnlinePlayers()) {
            // Do nothing if the players' current state allows them to bypass this check.
            UUID playerId = player.getUniqueId();
            User user = plugin.getOrCreateUser(playerId);
            Location current = player.getLocation();
            if (checkState(player, user, current)) {
                continue;
            }

            // Do not allow movements larger than 16 blocks distance or there will be serious lag.
            Location previous = user.getValidLocation();
            if (previous.distanceSquared(current) > 256) {
                player.teleport(previous);
                continue;
            }

            // Do nothing if the players' movement is valid.
            if (checkMovement(previous, current, player.isInsideVehicle())) {
                user.setValidLocation(current);
                continue;
            }

            // Teleport the player to the last valid location.
            player.teleport(previous);
            user.setTeleported(false);
        }
    }

    /**
     * Check to see if the players current state can skip a phase check.
     *
     * @param player the player to check for.
     * @param user   the players' user profile.
     * @return true if player can skip this current phase check.
     */
    private boolean checkState(Player player, User user, Location current) {
        if (player.hasPermission(Perm.AntiGlitch.PHASE) || player.isFlying() || player.isDead()
                || player.getGameMode() == GameMode.SPECTATOR || user.isTeleported()) {
            user.clearMovementTracking();
            return true;
        }

        // Do nothing if player does not have a previous valid location.
        Location previous = user.getValidLocation();
        if (previous == null) {
            user.setValidLocation(current);
            return true;
        }

        // Do nothing if player has changed worlds.
        if (previous.getWorld() != current.getWorld()) {
            user.clearMovementTracking();
            return true;
        }

        // Do nothing if player has not changed block x, y or z.
        if (current.getBlockX() == previous.getBlockX() &&
                current.getBlockY() == previous.getBlockY() &&
                current.getBlockZ() == previous.getBlockZ()) {
            return true;
        }

        // Current player state requires a movement check.
        return false;
    }

    /**
     * Check to see if the movement does not pass through solid blocks.
     *
     * @param previous the first position of movement.
     * @param current  the second position of movement.
     * @param vehicle  if the player is inside a during vehicle this movement.
     * @return true if movement is valid (does not pass through solid blocks).
     */
    private boolean checkMovement(Location previous, Location current, boolean vehicle) {
        // Calculate all possible blocks the player has moved through.
        int moveMinX = Math.min(previous.getBlockX(), current.getBlockX());
        int moveMaxX = Math.max(previous.getBlockX(), current.getBlockX());
        int moveMinY = Math.min(256, Math.min(previous.getBlockY(), current.getBlockY()));
        int moveMaxY = Math.min(256, Math.max(previous.getBlockY(), current.getBlockY()) + 1);
        int moveMinZ = Math.min(previous.getBlockZ(), current.getBlockZ());
        int moveMaxZ = Math.max(previous.getBlockZ(), current.getBlockZ());

        // Increment minimum Y by 1 if the player is currently inside a vehicle to prevent mine cart bugs.
        if (vehicle && moveMinY != 256) moveMinY++;

        // Clear movement does not need a pathfinding grid.
        Tile[][][] movement = null;
        for (int x = moveMinX; x <= moveMaxX; x++) {
            for (int z = moveMinZ; z <= moveMaxZ; z++) {
                for (int y = moveMinY; y <= moveMaxY; y++) {
                    Block block = previous.getWorld().getBlockAt(x, y, z);
                    if (!MaterialUtils.isFullBlock(block.getType()) || !isPassable(block, previous, current)) continue;

                    if (movement == null) {
                        movement = new Tile[moveMaxX - moveMinX + 1][moveMaxY - moveMinY + 1][moveMaxZ - moveMinZ + 1];
                    }
                    int diffX = moveMaxX - x;
                    int diffY = moveMaxY - y;
                    int diffZ = moveMaxZ - z;
                    Tile blocked = new Tile(diffX, diffY, diffZ);
                    blocked.setPassable(false);
                    movement[diffX][diffY][diffZ] = blocked;
                }
            }
        }
        if (movement == null) return true;

        for (int x = 0; x < movement.length; x++) {
            for (int y = 0; y < movement[x].length; y++) {
                for (int z = 0; z < movement[x][y].length; z++) {
                    if (movement[x][y][z] == null) movement[x][y][z] = new Tile(x, y, z);
                }
            }
        }

        return PathUtils.hasPath(movement,
                movement[moveMaxX - previous.getBlockX()][Math.max(0, moveMaxY - previous.getBlockY() - 1)][moveMaxZ - previous.getBlockZ()],
                movement[moveMaxX - current.getBlockX()][Math.max(0, moveMaxY - current.getBlockY() - 1)][moveMaxZ - current.getBlockZ()]);
    }

    /**
     * Checks if a players' movement could be classed as a phase if moved into a block.
     *
     * @param block    the block to check if the player has phased through.
     * @param previous the first position of movement.
     * @param current  the second position of movement.
     * @return if the players movement could be classed as a phase.
     */
    private boolean isPassable(Block block, Location previous, Location current) {
        // Movement boundaries.
        double moveMaxX = Math.max(previous.getX(), current.getX());
        double moveMinX = Math.min(previous.getX(), current.getX());
        double moveMaxY = Math.max(previous.getY(), current.getY()) + 1.8;
        double moveMinY = Math.min(previous.getY(), current.getY());
        double moveMaxZ = Math.max(previous.getZ(), current.getZ());
        double moveMinZ = Math.min(previous.getZ(), current.getZ());

        // Block boundaries.
        double blockMaxX = block.getLocation().getBlockX() + 1;
        double blockMinX = block.getLocation().getBlockX();
        double blockMaxY = block.getLocation().getBlockY() + 2;
        double blockMinY = block.getLocation().getBlockY();
        double blockMaxZ = block.getLocation().getBlockZ() + 1;
        double blockMinZ = block.getLocation().getBlockZ();

        // Determine whether the player is moving positively in each axis.
        boolean x = previous.getX() < current.getX();
        boolean y = previous.getY() < current.getY();
        boolean z = previous.getZ() < current.getZ();

        return  // Player is within both Y and Z coordinates and has entered through an X face.
                (moveMinX != moveMaxX && moveMinY <= blockMaxY && moveMaxY >= blockMinY && moveMinZ <= blockMaxZ && moveMaxZ >= blockMinZ &&
                        (x && moveMinX <= blockMinX && moveMaxX >= blockMinX || !x && moveMinX <= blockMaxX && moveMaxX >= blockMaxX)) ||

                        // Player is within both X and Z coordinates and has entered through a Y face.
                        (moveMinY != moveMaxY && moveMinX <= blockMaxX && moveMaxX >= blockMinX && moveMinZ <= blockMaxZ && moveMaxZ >= blockMinZ &&
                                (y && moveMinY <= blockMinY && moveMaxY >= blockMinY || !y && moveMinY <= blockMaxY && moveMaxY >= blockMaxY)) ||

                        // Player is within both X and Y coordinates and has entered through a Z face.
                        (moveMinZ != moveMaxZ && moveMinX <= blockMaxX && moveMaxX >= blockMinX && moveMinY <= blockMaxY && moveMaxY >= blockMinY &&
                                (z && moveMinZ <= blockMinZ && moveMaxZ >= blockMinZ || !z && moveMinZ <= blockMaxZ && moveMaxZ >= blockMaxZ));
    }

}
