/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-15. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.task;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;
import org.originmc.fbasics.FBasics;
import org.originmc.fbasics.entity.User;
import org.originmc.fbasics.settings.WildernessWorldSettings;

import java.util.ArrayDeque;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.logging.Level;

public final class WildernessSearchQueue implements Listener, Runnable {

    private static final int SEARCH_STEPS_PER_TICK = 8;
    private static final int MAX_FINAL_CLAIM_CHECKS_PER_TICK = 40_000;
    private static final long FINAL_CLAIM_TIME_PER_TICK = TimeUnit.MILLISECONDS.toNanos(8);

    private final FBasics plugin;
    private final ArrayDeque<WildernessTask> pending = new ArrayDeque<>();
    private BukkitTask scheduled;
    private WildernessTask current;
    private boolean mayLoadChunk;
    private int finalClaimChecksRemaining;
    private long finalClaimTimeRemaining;

    public WildernessSearchQueue(FBasics plugin) {
        this.plugin = plugin;
    }

    public boolean start(Player player, World world, WildernessWorldSettings worldSettings) {
        return start(player, world, worldSettings, (active, attempt) -> attempt.get());
    }

    public boolean start(Player player, World world, WildernessWorldSettings worldSettings, TeleportAction teleport) {
        User user = plugin.getOrCreateUser(player.getUniqueId());
        if (user.getWildernessTask() != null) return false;

        WildernessTask request = new WildernessTask(plugin, this, user, player, world, worldSettings, teleport);
        if (scheduled == null) {
            scheduled = Bukkit.getScheduler().runTaskTimer(plugin, this, 1L, 1L);
        }
        user.setWildernessTask(request);
        pending.addLast(request);
        return true;
    }

    @Override
    public void run() {
        mayLoadChunk = true;
        finalClaimChecksRemaining = MAX_FINAL_CLAIM_CHECKS_PER_TICK;
        finalClaimTimeRemaining = FINAL_CLAIM_TIME_PER_TICK;
        int steps = Math.min(SEARCH_STEPS_PER_TICK, pending.size());
        for (int step = 0; step < steps && !pending.isEmpty(); step++) {
            current = pending.removeFirst();
            try {
                current.step();
            } catch (RuntimeException | LinkageError failure) {
                plugin.getLogger().log(Level.WARNING, "Could not complete a wilderness search.", failure);
                current.fail();
            } finally {
                if (current.isActive()) pending.addLast(current);
                current = null;
            }
        }
        stopIfIdle();
    }

    boolean reserveChunkLoad() {
        if (!mayLoadChunk) return false;
        mayLoadChunk = false;
        return true;
    }

    boolean canVerifyClaimArea(long areaSize) {
        return areaSize <= MAX_FINAL_CLAIM_CHECKS_PER_TICK;
    }

    boolean reserveClaimVerification(long areaSize) {
        if (finalClaimTimeRemaining <= 0 || areaSize > finalClaimChecksRemaining) return false;
        finalClaimChecksRemaining -= (int) areaSize;
        return true;
    }

    boolean verifyClaims(WildernessFactionsTask claims) {
        long started = System.nanoTime();
        try {
            return claims.recheckArea(started + finalClaimTimeRemaining);
        } finally {
            finalClaimTimeRemaining -= System.nanoTime() - started;
        }
    }

    void remove(WildernessTask request) {
        if (request != current) pending.remove(request);
        stopIfIdle();
    }

    public void cancelAll() {
        if (current != null) current.cancel();
        // Cancel while the request is at the front. Removing it first would force a second
        // unsuccessful linear scan over the whole queue for every request.
        while (!pending.isEmpty()) {
            WildernessTask request = pending.peekFirst();
            if (request.isActive()) request.cancel();
            else pending.removeFirst();
        }
        stopIfIdle();
    }

    @EventHandler
    public void cancelOnQuit(PlayerQuitEvent event) {
        User user = plugin.getUsers().get(event.getPlayer().getUniqueId());
        if (user != null && user.getWildernessTask() != null && user.getWildernessTask().belongsTo(event.getPlayer())) {
            user.getWildernessTask().cancel();
        }
    }

    private void stopIfIdle() {
        if (scheduled != null && pending.isEmpty() && current == null) {
            scheduled.cancel();
            scheduled = null;
        }
    }

    public interface TeleportAction {
        TeleportOutcome complete(BooleanSupplier requestActive, Supplier<TeleportOutcome> teleport);
    }

    public enum TeleportOutcome {
        SUCCESS, VETOED, REJECTED
    }
}
