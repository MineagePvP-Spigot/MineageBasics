/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.listener;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.originmc.fbasics.FBasics;
import org.originmc.fbasics.Perm;
import org.originmc.fbasics.util.BukkitUtils;

public final class InventoryDupeListener implements Listener {

    private final FBasics plugin;

    public InventoryDupeListener(FBasics plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void removeDupedItems(PlayerInteractEvent event) {
        // Do nothing if this module is not enabled.
        if (!plugin.getSettings().getAntiGlitchSettings().isInventoryDupe()) return;

        // Do nothing if player has permission.
        Player player = event.getPlayer();
        if (player.hasPermission(Perm.AntiGlitch.INVENTORY_DUPE)) return;

        ItemStack hand = player.getItemInHand();
        if (hand != null && hand.getAmount() <= 0) {
            player.setItemInHand(null);
        }

        ItemStack offHand = BukkitUtils.getOffHand(player);
        if (offHand != null && offHand.getAmount() <= 0) {
            BukkitUtils.clearOffHand(player);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void removeDupedItems(ItemSpawnEvent event) {
        // Do nothing if this module is not enabled.
        if (!plugin.getSettings().getAntiGlitchSettings().isInventoryDupe()) return;

        // Do nothing if item stack size is greater than 0.
        if (event.getEntity().getItemStack().getAmount() > 0) return;

        // Remove duped item.
        event.setCancelled(true);
    }

}
