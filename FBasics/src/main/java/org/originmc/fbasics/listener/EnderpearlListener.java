/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.listener;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.Event.Result;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.inventory.ItemStack;
import org.bukkit.material.Door;
import org.bukkit.material.MaterialData;
import org.bukkit.material.Openable;
import org.bukkit.projectiles.ProjectileSource;
import org.originmc.fbasics.FBasics;
import org.originmc.fbasics.Perm;
import org.originmc.fbasics.entity.User;
import org.originmc.fbasics.settings.AntiGlitchEnderpearlsSettings;
import org.originmc.fbasics.util.DurationUtils;
import org.originmc.fbasics.util.MaterialUtils;
import org.originmc.fbasics.util.MessageUtils;
import org.originmc.fbasics.util.PlayerClearance;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class EnderpearlListener implements Listener {

    private final FBasics plugin;
    private final Map<UUID, DoorInteraction> pendingDoors = new HashMap<>();

    public EnderpearlListener(FBasics plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    private AntiGlitchEnderpearlsSettings settings() {
        return plugin.getSettings().getAntiGlitchSettings().getEnderpearls();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void correctTeleport(PlayerTeleportEvent event) {
        AntiGlitchEnderpearlsSettings settings = settings();
        if (!settings.isCorrectTeleport() || event.getCause() != TeleportCause.ENDER_PEARL) return;

        Location requested = event.getTo();
        if (requested != null && PlayerClearance.isClear(requested)) return;
        if (requested != null) {
            Location adjusted = requested.clone();
            // Keep the same horizontal position and verify the entire player space at each height.
            adjusted.setY(Math.floor(requested.getY()));
            if (PlayerClearance.isClear(adjusted) || PlayerClearance.isClear(adjusted.subtract(0, 1, 0))) {
                event.setTo(adjusted);
                return;
            }
        }
        event.setCancelled(true);
        MessageUtils.sendMessage(event.getPlayer(), settings.getDisableWithinBlockMessage());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void denyEnderpearlFactions(PlayerTeleportEvent event) {
        // Do nothing if not teleported by an enderpearl.
        if (event.getCause() != TeleportCause.ENDER_PEARL) return;

        // Do nothing if player has permission.
        Player player = event.getPlayer();
        if (player.hasPermission(Perm.AntiGlitch.ENDERPEARLS_FACTION)) return;

        // Do nothing if if player has access to teleport into this territory.
        Location location = event.getTo();
        if (location == null) return;
        AntiGlitchEnderpearlsSettings settings = settings();
        if (plugin.getFactions().hasAccess(player, location, settings.getFactions(), settings.getFactionsMode())) {
            return;
        }

        // Deny teleportation as it is inside another factions territory.
        event.setCancelled(true);

        // Give player back their enderpearl.
        player.getInventory().addItem(new ItemStack(Material.ENDER_PEARL, 1));

        // Send player a message.
        MessageUtils.sendMessage(player, settings.getFactionsMessage());
    }

    @EventHandler(priority = EventPriority.LOW)
    public void denyEnderpearlBlocks(PlayerInteractEvent event) {
        // Do nothing if this module is not enabled.
        AntiGlitchEnderpearlsSettings settings = settings();
        if (!settings.isDisableWithinBlock()) return;

        // Do nothing if player has permission.
        Player player = event.getPlayer();
        if (player.hasPermission(Perm.AntiGlitch.ENDERPEARLS_WITHIN_BLOCK)) return;

        if (!isPearlUse(event)) return;

        // Do nothing if player is not within a solid block.
        Block block = player.getLocation().getBlock();
        if (!MaterialUtils.isFullBlock(block.getRelative(BlockFace.UP).getType()) &&
                !MaterialUtils.isFullBlock(block.getType())) {
            return;
        }

        event.setUseItemInHand(Result.DENY);
        MessageUtils.sendMessage(player, settings.getDisableWithinBlockMessage());
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void denyEnderpearlCooldown(PlayerInteractEvent event) {
        AntiGlitchEnderpearlsSettings settings = settings();
        if (settings.getCooldown() <= 0 && settings.getDoorCooldown() <= 0) return;
        if (!isPearlUse(event)) return;

        // Do nothing if player has permission.
        Player player = event.getPlayer();
        if (player.hasPermission(Perm.AntiGlitch.ENDERPEARLS_COOLDOWN)) return;

        // A second interaction may arrive before the next server tick.
        finishDoorInteraction(pendingDoors.get(player.getUniqueId()));

        // Deny event if user is already throwing an enderpearl.
        User user = plugin.getOrCreateUser(player.getUniqueId());
        if (user.isThrowingPearl()) {
            denyPearlUse(event, settings.getMultipleMessage());
            return;
        }

        long remaining = settings.getRemainingCooldown(user);
        if (remaining == 0) return;

        denyPearlUse(event, settings.getCooldownMessage()
                .replace("{time}", DurationUtils.format(((remaining + 999) / 1000) * 1000)));
    }

    private boolean isPearlUse(PlayerInteractEvent event) {
        Action action = event.getAction();
        return (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK)
                && event.useItemInHand() != Result.DENY && event.getMaterial() == Material.ENDER_PEARL;
    }

    private void denyPearlUse(PlayerInteractEvent event, String message) {
        event.setUseItemInHand(Result.DENY);
        // A door may still open when an enderpearl is held. Do not announce a denied throw for that click.
        Block clicked = event.getClickedBlock();
        if (clicked == null || !MaterialUtils.isHandOpenableDoor(clicked.getType())) {
            MessageUtils.sendMessage(event.getPlayer(), message);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void setEnderpearlCooldown(PlayerTeleportEvent event) {
        // Do nothing if not teleported by an enderpearl.
        if (event.getCause() != TeleportCause.ENDER_PEARL) return;

        // Do nothing if player has permission.
        Player player = event.getPlayer();
        if (player.hasPermission(Perm.AntiGlitch.ENDERPEARLS_COOLDOWN)) return;

        AntiGlitchEnderpearlsSettings settings = settings();
        if (settings.getCooldown() <= 0) return;

        // Set the users' enderpearl cooldown.
        User user = plugin.getOrCreateUser(player.getUniqueId());
        user.setEnderpearlCooldown(System.currentTimeMillis() + settings.getCooldown());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void setDoorCooldown(PlayerInteractEvent event) {
        AntiGlitchEnderpearlsSettings settings = settings();
        Player player = event.getPlayer();
        if (settings.getDoorCooldown() <= 0 || event.getAction() != Action.RIGHT_CLICK_BLOCK
                || event.useInteractedBlock() == Result.DENY
                || player.hasPermission(Perm.AntiGlitch.ENDERPEARLS_COOLDOWN)) return;
        Block block = event.getClickedBlock();
        if (block == null || !MaterialUtils.isHandOpenableDoor(block.getType())) return;
        UUID playerId = player.getUniqueId();
        finishDoorInteraction(pendingDoors.get(playerId));

        Material type = block.getType();
        MaterialData data = block.getState().getData();
        if (data instanceof Door && ((Door) data).isTopHalf()) {
            block = block.getRelative(BlockFace.DOWN);
        }
        if (block.getType() != type || !Boolean.FALSE.equals(isDoorOpen(block))) return;

        DoorInteraction pending = new DoorInteraction(event, block, type, settings);
        pendingDoors.put(playerId, pending);
        Bukkit.getScheduler().runTask(plugin, () -> finishDoorInteraction(pending));
    }

    private Boolean isDoorOpen(Block block) {
        MaterialData data = block.getState().getData();
        if (!(data instanceof Openable) || (data instanceof Door && ((Door) data).isTopHalf())) return null;
        return ((Openable) data).isOpen();
    }

    private void finishDoorInteraction(DoorInteraction pending) {
        if (pending == null) return;
        Player player = pending.event.getPlayer();
        UUID playerId = player.getUniqueId();
        if (!pendingDoors.remove(playerId, pending) || Bukkit.getPlayer(playerId) != player
                || settings() != pending.settings || pending.event.useInteractedBlock() == Result.DENY
                || pending.block.getType() != pending.type || !Boolean.TRUE.equals(isDoorOpen(pending.block))) return;

        User user = plugin.getOrCreateUser(playerId);
        user.setEnderpearlDoorCooldown(System.currentTimeMillis() + pending.settings.getDoorCooldown());
    }

    @EventHandler
    public void cancelPendingDoor(PlayerQuitEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        DoorInteraction pending = pendingDoors.get(playerId);
        if (pending != null && pending.event.getPlayer() == event.getPlayer()) pendingDoors.remove(playerId);
    }

    private static final class DoorInteraction {
        private final PlayerInteractEvent event;
        private final Block block;
        private final Material type;
        private final AntiGlitchEnderpearlsSettings settings;

        private DoorInteraction(PlayerInteractEvent event, Block block, Material type, AntiGlitchEnderpearlsSettings settings) {
            this.event = event;
            this.block = block;
            this.type = type;
            this.settings = settings;
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void setCurrentPearl(ProjectileLaunchEvent event) {
        // Do nothing if entity that died was not an enderpearl.
        if (event.getEntityType() != EntityType.ENDER_PEARL) return;

        // Do nothing if shooter was not a player.
        EnderPearl enderpearl = (EnderPearl) event.getEntity();
        ProjectileSource shooter = enderpearl.getShooter();
        if (!(shooter instanceof Player)) return;

        Player player = (Player) shooter;
        if (player.hasPermission(Perm.AntiGlitch.ENDERPEARLS_COOLDOWN)) return;
        AntiGlitchEnderpearlsSettings settings = settings();
        if (settings.getCooldown() <= 0 && settings.getDoorCooldown() <= 0) return;

        User user = plugin.getOrCreateUser(player.getUniqueId());
        user.setPearl(new WeakReference<>(enderpearl));
    }

}
