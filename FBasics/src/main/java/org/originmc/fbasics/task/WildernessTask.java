/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.task;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.originmc.fbasics.FBasics;
import org.originmc.fbasics.Perm;
import org.originmc.fbasics.entity.User;
import org.originmc.fbasics.listener.NetherRoofListener;
import org.originmc.fbasics.settings.WildernessSettings;
import org.originmc.fbasics.settings.WildernessWorldSettings;
import org.originmc.fbasics.util.MessageUtils;
import org.originmc.fbasics.util.PlayerClearance;

import java.util.Random;
import java.util.concurrent.TimeUnit;

import static org.originmc.fbasics.util.BukkitUtils.LEGACY_WORLD_BORDER_LIMIT;

public final class WildernessTask {

    static final int WORLD_LIMIT = LEGACY_WORLD_BORDER_LIMIT;
    private static final long SEARCH_TIMEOUT = TimeUnit.MINUTES.toNanos(2);
    private static final Random RANDOM = new Random();

    private final FBasics plugin;
    private final WildernessSearchQueue queue;
    private final User user;
    private final Player player;
    private final World world;
    private final WildernessSettings settings;
    private final WildernessWorldSettings worldSettings;
    private final WildernessSearchQueue.TeleportAction teleport;
    private final long startedAt = System.nanoTime();

    private int attempts;
    private Location candidate;
    private WildernessFactionsTask claimSearch;

    WildernessTask(FBasics plugin, WildernessSearchQueue queue, User user, Player player,
                   World world, WildernessWorldSettings worldSettings, WildernessSearchQueue.TeleportAction teleport) {
        this.plugin = plugin;
        this.queue = queue;
        this.user = user;
        this.player = player;
        this.world = world;
        this.settings = plugin.getSettings().getWildernessSettings();
        this.worldSettings = worldSettings;
        this.teleport = teleport;
    }

    void step() {
        if (!isActive() || !isConnected()) {
            cancel();
            return;
        }
        if (Bukkit.getWorld(world.getUID()) != world || System.nanoTime() - startedAt >= SEARCH_TIMEOUT
                || (settings.getFactionsRadius() >= 0 && !plugin.isFactionsAvailableForWilderness())) {
            fail();
            return;
        }
        if (candidate == null && !chooseCandidate()) {
            fail();
            return;
        }
        if (!isInsideBorder(candidate)) {
            candidate = null;
            return;
        }
        if (claimSearch != null) {
            if (!queue.canVerifyClaimArea(claimSearch.areaSize())) {
                fail();
                return;
            }
            switch (claimSearch.checkNext()) {
                case SEARCHING:
                    return;
                case DENIED:
                    candidate = null;
                    return;
                case ALLOWED:
                    break;
            }
        }

        int x = candidate.getBlockX();
        int z = candidate.getBlockZ();
        if (!world.isChunkLoaded(x >> 4, z >> 4)) {
            if (!queue.reserveChunkLoad()) return;
            if (!world.loadChunk(x >> 4, z >> 4, true)) {
                candidate = null;
                return;
            }
        }

        // Chunk loading can fire events that reload the plugin or change the world border.
        if (!isActive()) return;
        if (!isInsideBorder(candidate) || !world.isChunkLoaded(x >> 4, z >> 4)) {
            candidate = null;
            return;
        }
        Location destination = findDestination(x, z);
        if (destination == null) {
            candidate = null;
            return;
        }
        if (!isConnected()) {
            cancel();
            return;
        }
        if (claimSearch != null && !queue.reserveClaimVerification(claimSearch.areaSize())) return;
        WildernessSearchQueue.TeleportOutcome outcome = teleport.complete(() -> isActive() && isConnected(),
                () -> teleportIfStillSafe(destination));
        if (outcome == WildernessSearchQueue.TeleportOutcome.VETOED) {
            fail();
            return;
        }
        if (outcome == WildernessSearchQueue.TeleportOutcome.REJECTED) {
            cancel();
            return;
        }
        cancel();
        if (isConnected()) {
            Location actual = player.getLocation();
            MessageUtils.sendMessage(player, settings.getSuccessMessage()
                    .replace("{x}", String.valueOf(actual.getBlockX()))
                    .replace("{y}", String.valueOf(actual.getBlockY()))
                    .replace("{z}", String.valueOf(actual.getBlockZ()))
                    .replace("{world}", actual.getWorld().getName()));
        }
    }

    private WildernessSearchQueue.TeleportOutcome teleportIfStillSafe(Location destination) {
        if (!isActive() || !isConnected()) return WildernessSearchQueue.TeleportOutcome.REJECTED;

        // Command and economy hooks may change the world while authorizing a paid request.
        if (Bukkit.getWorld(world.getUID()) != world || !isInsideBorder(destination)
                || !world.isChunkLoaded(destination.getBlockX() >> 4, destination.getBlockZ() >> 4)
                || (mustStayUnderNetherRoof() && destination.getY() >= NetherRoofListener.ROOF_HEIGHT)
                || !isSafe(destination)) {
            return WildernessSearchQueue.TeleportOutcome.VETOED;
        }
        // Recheck the complete neighborhood after terrain, permission, and payment callbacks.
        if (claimSearch != null && !queue.verifyClaims(claimSearch)) return WildernessSearchQueue.TeleportOutcome.VETOED;
        if (!isActive() || !isConnected()) return WildernessSearchQueue.TeleportOutcome.REJECTED;
        return player.teleport(destination) ? WildernessSearchQueue.TeleportOutcome.SUCCESS
                : WildernessSearchQueue.TeleportOutcome.VETOED;
    }

    boolean isActive() {
        return user.getWildernessTask() == this;
    }

    boolean belongsTo(Player session) {
        return player == session;
    }

    public void cancel() {
        if (!isActive()) return;
        user.setWildernessTask(null);
        queue.remove(this);
    }

    void fail() {
        if (!isActive()) return;
        cancel();
        if (isConnected()) {
            MessageUtils.sendMessage(player, settings.getAttemptsMessage()
                    .replace("{attempts}", String.valueOf(settings.getAttempts())));
        }
    }

    private boolean isConnected() {
        return Bukkit.getPlayer(player.getUniqueId()) == player && player.isOnline();
    }

    private boolean chooseCandidate() {
        if (attempts >= settings.getAttempts()) return false;

        // Keep the original range as the full width. Limit it to the border before sampling.
        WorldBorder border = world.getWorldBorder();
        Location center = border.getCenter();
        double halfSize = border.getSize() / 2.0;
        Integer x = pickCoordinate(worldSettings.getCenterX(), center.getX(), halfSize);
        Integer z = pickCoordinate(worldSettings.getCenterZ(), center.getZ(), halfSize);
        if (x == null || z == null) return false;

        attempts++;
        candidate = new Location(world, x + 0.5, 0, z + 0.5);
        claimSearch = settings.getFactionsRadius() >= 0 && plugin.hasFactionsIntegration()
                ? new WildernessFactionsTask(candidate, settings.getFactionsRadius(), plugin.getFactions())
                : null;
        return true;
    }

    private Integer pickCoordinate(int center, double borderCenter, double halfSize) {
        int width = worldSettings.getRange();
        long rangeStart = (long) center - width / 2;
        long minimum = Math.max(rangeStart, (long) Math.ceil(Math.max(-WORLD_LIMIT, borderCenter - halfSize) - 0.5));
        long maximum = Math.min(rangeStart + width, (long) Math.ceil(Math.min(WORLD_LIMIT, borderCenter + halfSize) - 0.5));
        if (minimum >= maximum) return null;
        return (int) minimum + RANDOM.nextInt((int) (maximum - minimum));
    }

    private boolean isInsideBorder(Location location) {
        WorldBorder border = world.getWorldBorder();
        Location center = border.getCenter();
        double halfSize = border.getSize() / 2.0;
        return Math.abs(location.getX()) < WORLD_LIMIT && Math.abs(location.getZ()) < WORLD_LIMIT
                && location.getX() >= center.getX() - halfSize && location.getX() < center.getX() + halfSize
                && location.getZ() >= center.getZ() - halfSize && location.getZ() < center.getZ() + halfSize;
    }

    private Location findDestination(int x, int z) {
        int top = world.getHighestBlockYAt(x, z);
        boolean belowRoof = mustStayUnderNetherRoof();
        int highest = Math.min(top, world.getMaxHeight() - 2);
        if (belowRoof) highest = Math.min(highest, NetherRoofListener.ROOF_HEIGHT - 1);
        Location destination = candidate.clone();
        int lowest = belowRoof ? 1 : Math.max(1, top);
        for (int y = highest; y >= lowest; y--) {
            destination.setY(y);
            if (isSafe(destination)) return destination;
        }
        return null;
    }

    private boolean mustStayUnderNetherRoof() {
        return world.getEnvironment() == World.Environment.NETHER
                && plugin.getSettings().getAntiGlitchSettings().isNetherRoof()
                && !player.hasPermission(Perm.AntiGlitch.NETHER_ROOF);
    }

    private boolean isSafe(Location destination) {
        Block block = destination.getBlock();
        Block floor = block.getRelative(BlockFace.DOWN);
        return floor.getType().isSolid() && !settings.getDeniedBlocks().contains(floor.getType())
                && block.isEmpty() && block.getRelative(BlockFace.UP).isEmpty()
                && PlayerClearance.isClear(destination);
    }
}
