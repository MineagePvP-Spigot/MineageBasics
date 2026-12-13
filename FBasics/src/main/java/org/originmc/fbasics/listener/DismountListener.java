/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.listener;

import com.google.common.collect.ImmutableSet;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.event.vehicle.VehicleExitEvent;
import org.originmc.fbasics.FBasics;
import org.originmc.fbasics.Perm;
import org.originmc.fbasics.settings.AntiGlitchSettings;
import org.originmc.fbasics.util.MaterialUtils;
import org.originmc.fbasics.util.PlayerClearance;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.bukkit.block.BlockFace.*;

public final class DismountListener implements Listener {

    private static final ImmutableSet<BlockFace> SURROUNDING = ImmutableSet.of(
            SELF, NORTH, NORTH_EAST, NORTH_WEST, SOUTH, SOUTH_EAST, SOUTH_WEST, EAST, WEST, UP
    );

    private final FBasics plugin;
    private final Map<UUID, VehicleExitEvent> pendingExits = new HashMap<>();

    public DismountListener(FBasics plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void denyDismountClipping(final VehicleExitEvent event) {
        AntiGlitchSettings settings = plugin.getSettings().getAntiGlitchSettings();
        if (!settings.isDismountClipping()) return;

        // Do nothing if exited was not a player.
        if (!(event.getExited() instanceof Player)) return;

        // Do nothing if player has permission.
        Player player = (Player) event.getExited();
        if (player.hasPermission(Perm.AntiGlitch.DISMOUNT_CLIPPING)) return;

        UUID playerId = player.getUniqueId();
        pendingExits.remove(playerId);
        Location vehicle = event.getVehicle().getLocation();
        Location playerLocation = player.getLocation();
        Location seat = new Location(vehicle.getWorld(), vehicle.getBlockX() + 0.5, vehicle.getBlockY(),
                vehicle.getBlockZ() + 0.5, playerLocation.getYaw(), playerLocation.getPitch());
        Location destination = hasClearance(seat) ? seat : seat.clone().add(0, 1, 0);
        if (!hasClearance(destination)) {
            event.setCancelled(true);
            return;
        }

        pendingExits.put(playerId, event);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!pendingExits.remove(playerId, event) || event.isCancelled() || Bukkit.getPlayer(playerId) != player
                    || player.isDead() || player.isInsideVehicle() || player.hasPermission(Perm.AntiGlitch.DISMOUNT_CLIPPING)
                    || plugin.getSettings().getAntiGlitchSettings() != settings) return;

            // Keep the native exit whenever the rider actually has room.
            Location current = player.getLocation();
            if (current.getWorld() == destination.getWorld() && current.distanceSquared(destination) <= 16
                    && !PlayerClearance.isClear(current) && hasClearance(destination)) {
                Location correction = destination.clone();
                correction.setYaw(current.getYaw());
                correction.setPitch(current.getPitch());
                player.teleport(correction);
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void forgetExitAfterTeleport(PlayerTeleportEvent event) {
        // Legacy servers may fire UNKNOWN teleports while calculating the native exit.
        if (event.getCause() == TeleportCause.UNKNOWN && event.getPlayer().isInsideVehicle()) return;
        Location from = event.getFrom();
        Location to = event.getTo();
        // The 1.8 dismount position packet can publish an unchanged position.
        // A position change represents a newer destination and invalidates the correction.
        if (from != null && to != null && (from.getWorld() != to.getWorld() || from.getX() != to.getX() || from.getY() != to.getY()
                || from.getZ() != to.getZ())) {
            pendingExits.remove(event.getPlayer().getUniqueId());
        }
    }

    private boolean hasClearance(Location location) {
        int feetY = location.getBlockY();
        return feetY >= 0 && feetY < location.getWorld().getMaxHeight() - 1 && PlayerClearance.isClear(location);
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void denyDismountClipping(CreatureSpawnEvent event) {
        // Do nothing if this module is not enabled.
        if (!plugin.getSettings().getAntiGlitchSettings().isDismountClipping()) return;

        // Do nothing if entity is not a horse.
        if (event.getEntityType() != EntityType.HORSE) return;
        SpawnReason reason = event.getSpawnReason();
        if (reason != SpawnReason.SPAWNER_EGG && reason != SpawnReason.DISPENSE_EGG) return;

        // Cancel event if any surrounding blocks to the spawned horse are solid.
        Block block = event.getEntity().getLocation().getBlock();
        for (BlockFace blockFace : SURROUNDING) {
            if (MaterialUtils.isFullBlock(block.getRelative(blockFace).getType())) {
                event.setCancelled(true);
                return;
            }
        }
    }

}
