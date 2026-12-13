/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.listener;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.originmc.fbasics.FBasics;
import org.originmc.fbasics.Perm;
import org.originmc.fbasics.settings.AntiGlitchSettings;
import org.originmc.fbasics.util.MessageUtils;

public final class NetherRoofListener implements Listener {

    public static final int ROOF_HEIGHT = 126;

    private final FBasics plugin;

    public NetherRoofListener(FBasics plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void denyRoofTeleport(PlayerTeleportEvent event) {
        final Player player = event.getPlayer();
        if (!isAboveRoof(event.getTo()) || !warnIfRestricted(player)) return;
        event.setCancelled(true);

        // Give player back their enderpearl if they used an enderpearl.
        if (event.getCause() == PlayerTeleportEvent.TeleportCause.ENDER_PEARL) {
            player.getInventory().addItem(new ItemStack(Material.ENDER_PEARL, 1));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void denyRoofMovement(PlayerMoveEvent event) {
        // Let players already above the cutoff return below it.
        if (event instanceof PlayerTeleportEvent || isAboveRoof(event.getFrom()) || !isAboveRoof(event.getTo())) return;
        if (warnIfRestricted(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void denyDestroy(BlockBreakEvent event) {
        if (isRoofBlock(event.getBlock()) && warnIfRestricted(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void denyPlace(BlockPlaceEvent event) {
        if (isRoofBlock(event.getBlock()) && warnIfRestricted(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    private boolean isAboveRoof(Location location) {
        return location != null && location.getWorld() != null && location.getY() >= ROOF_HEIGHT
                && location.getWorld().getEnvironment() == World.Environment.NETHER;
    }

    private boolean isRoofBlock(Block block) {
        return block.getY() >= ROOF_HEIGHT && block.getWorld().getEnvironment() == World.Environment.NETHER;
    }

    private boolean warnIfRestricted(Player player) {
        AntiGlitchSettings settings = plugin.getSettings().getAntiGlitchSettings();
        if (!settings.isNetherRoof() || player.hasPermission(Perm.AntiGlitch.NETHER_ROOF)) return false;
        MessageUtils.sendMessage(player, settings.getNetherRoofMessage());
        return true;
    }

}
