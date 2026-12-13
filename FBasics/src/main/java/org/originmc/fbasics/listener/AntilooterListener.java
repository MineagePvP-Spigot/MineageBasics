/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.listener;

import org.bukkit.Bukkit;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ItemDespawnEvent;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.player.PlayerPickupItemEvent;
import org.bukkit.scheduler.BukkitTask;
import org.originmc.fbasics.FBasics;
import org.originmc.fbasics.Perm;
import org.originmc.fbasics.entity.User;
import org.originmc.fbasics.settings.AntiLooterSettings;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

import static org.originmc.fbasics.util.DurationUtils.calculateRemaining;
import static org.originmc.fbasics.util.DurationUtils.format;
import static org.originmc.fbasics.util.MessageUtils.sendMessage;

public final class AntilooterListener implements Listener {

    private final FBasics plugin;
    private final Map<Integer, DeathDrops> nativeDeaths = new HashMap<>();
    private final Map<UUID, Protection> protectedItems = new HashMap<>();
    private final NavigableMap<Long, Set<UUID>> expirations = new TreeMap<>();
    private final Set<Item> pendingRetirement = new HashSet<>();
    private boolean deathCleanupScheduled;
    private BukkitTask expirationTask;

    public AntilooterListener(FBasics plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void denyPickup(PlayerPickupItemEvent event) {
        Player player = event.getPlayer();
        if (player.hasPermission(Perm.ANTILOOTER)) return;

        Protection protection = protectionFor(event.getItem());
        UUID playerId = player.getUniqueId();
        if (protection == null || protection.owner.equals(playerId)) return;

        // Bukkit calls this event before transferring any items, and a pickup may be partial.
        event.setCancelled(true);

        User user = plugin.getOrCreateUser(playerId);
        if (calculateRemaining(user.getLooterMessageCooldown()) > 0) return;

        sendMessage(player, settings().getProtectedMessage()
                .replace("{time}", format(calculateRemaining(protection.expiresAt))));
        user.setLooterMessageCooldown(System.currentTimeMillis() + 1000);
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void denyInventoryPickup(InventoryPickupItemEvent event) {
        if (protectionFor(event.getItem()) != null) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void denyIncompatibleMerge(ItemMergeEvent event) {
        Protection source = protectionFor(event.getEntity());
        Protection target = protectionFor(event.getTarget());
        if (source == null && target == null) return;
        if (source == null || target == null || !source.owner.equals(target.owner) || source.expiresAt != target.expiresAt) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void checkRetirement(PlayerPickupItemEvent event) {
        checkRetirement(event.getItem());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void checkRetirement(InventoryPickupItemEvent event) {
        checkRetirement(event.getItem());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void checkRetirement(ItemMergeEvent event) {
        checkRetirement(event.getEntity());
        checkRetirement(event.getTarget());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void checkRetirement(ItemDespawnEvent event) {
        checkRetirement(event.getEntity());
    }

    private void checkRetirement(Item item) {
        if (!protectedItems.containsKey(item.getUniqueId())) return;
        boolean schedule = pendingRetirement.isEmpty();
        pendingRetirement.add(item);
        if (!schedule) return;

        // A pickup event can leave some items on the ground. Check the entity after
        // Bukkit finishes the transfer, merge or despawn, including late cancellations.
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (Item pending : pendingRetirement) {
                if (pending.isDead()) forget(pending.getUniqueId());
            }
            pendingRetirement.clear();
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void rememberDeath(PlayerDeathEvent event) {
        AntiLooterSettings settings = settings();
        if (!settings.isEnabled() || settings.getDuration() <= 0) return;

        int depth = nativeDeathDepth(false);
        if (depth == 0) return;

        Player killer = event.getEntity().getKiller();
        if (killer == null) {
            nativeDeaths.remove(depth);
            return;
        }
        nativeDeaths.put(depth, new DeathDrops(event, killer, settings.getDuration()));
        if (!deathCleanupScheduled) {
            deathCleanupScheduled = true;
            Bukkit.getScheduler().runTask(plugin, () -> {
                nativeDeaths.clear();
                deathCleanupScheduled = false;
            });
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void protectNativeDrop(ItemSpawnEvent event) {
        if (nativeDeaths.isEmpty() || !settings().isEnabled()) return;

        DeathDrops death = nativeDeaths.get(nativeDeathDepth(true));
        if (death == null || death.event.getKeepInventory()) return;

        UUID itemId = event.getEntity().getUniqueId();
        forget(itemId);
        protectedItems.put(itemId, death.protection);
        expirations.computeIfAbsent(death.protection.expiresAt, expiry -> new HashSet<>()).add(itemId);
        if (expirationTask == null) {
            expirationTask = Bukkit.getScheduler().runTaskTimer(plugin, this::expireProtection, 20L, 20L);
        }
        if (!death.notified) {
            death.notified = true;
            sendMessage(death.killer, settings().getDroppedMessage().replace("{time}", format(death.duration)));
        }
    }

    private Protection protectionFor(Item item) {
        if (!settings().isEnabled()) return null;
        UUID itemId = item.getUniqueId();
        Protection protection = protectedItems.get(itemId);
        if (protection == null || calculateRemaining(protection.expiresAt) > 0) return protection;
        forget(itemId);
        return null;
    }

    private void forget(UUID itemId) {
        Protection protection = protectedItems.remove(itemId);
        if (protection == null) return;
        Set<UUID> items = expirations.get(protection.expiresAt);
        items.remove(itemId);
        if (items.isEmpty()) expirations.remove(protection.expiresAt);
    }

    private void expireProtection() {
        long now = System.currentTimeMillis();
        while (!expirations.isEmpty() && expirations.firstKey() <= now) {
            for (UUID itemId : expirations.pollFirstEntry().getValue()) {
                protectedItems.remove(itemId);
            }
        }
        if (expirations.isEmpty()) {
            expirationTask.cancel();
            expirationTask = null;
        }
    }

    // CraftBukkit 1.8.8 fires ItemSpawnEvent synchronously from the death factory after
    // every death listener has run. The factory calls CraftWorld directly for native loot.
    // Checking that caller avoids claiming other items spawned by death or spawn listeners.
    // The call depth distinguishes a different death triggered by one of those listeners.
    private int nativeDeathDepth(boolean requireNativeDrop) {
        StackTraceElement[] stack = Thread.currentThread().getStackTrace();
        int depth = 0;
        int spawnCalls = 0;
        int dispatch = -1;
        for (int i = 1; i < stack.length; i++) {
            StackTraceElement frame = stack[i];
            if (dispatch == -1 && frame.getClassName().equals("org.bukkit.plugin.SimplePluginManager")
                    && frame.getMethodName().equals("callEvent")) dispatch = i;
            if (!frame.getClassName().startsWith("org.bukkit.craftbukkit.")
                    || !frame.getClassName().endsWith(".event.CraftEventFactory")) continue;
            if (requireNativeDrop && depth == 0 && frame.getMethodName().equals("callItemSpawnEvent")) {
                if (++spawnCalls == 1 && dispatch != i - 1) return 0;
            }
            if (!frame.getMethodName().equals("callPlayerDeathEvent")) continue;
            if (depth == 0) {
                if (requireNativeDrop) {
                    StackTraceElement callee = stack[i - 1];
                    if (spawnCalls != 1 || !callee.getClassName().startsWith("org.bukkit.craftbukkit.")
                            || !callee.getClassName().endsWith(".CraftWorld")
                            || !callee.getMethodName().equals("dropItemNaturally")) return 0;
                } else if (dispatch != i - 1) {
                    return 0;
                }
            }
            depth++;
        }
        return depth;
    }

    private AntiLooterSettings settings() {
        return plugin.getSettings().getAntiLooterSettings();
    }

    private static final class DeathDrops {
        private final PlayerDeathEvent event;
        private final Player killer;
        private final long duration;
        private final Protection protection;
        private boolean notified;

        private DeathDrops(PlayerDeathEvent event, Player killer, long duration) {
            this.event = event;
            this.killer = killer;
            this.duration = duration;
            this.protection = new Protection(killer.getUniqueId(), System.currentTimeMillis() + duration);
        }
    }

    private static final class Protection {
        private final UUID owner;
        private final long expiresAt;

        private Protection(UUID owner, long expiresAt) {
            this.owner = owner;
            this.expiresAt = expiresAt;
        }
    }

}
