/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.listener;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.originmc.fbasics.FBasics;
import org.originmc.fbasics.settings.AntiGlitchSettings;

import java.util.HashSet;
import java.util.Set;

public final class DispenserListener implements Listener {

    private final FBasics plugin;
    private final Set<Block> pendingCleanup = new HashSet<>();

    public DispenserListener(FBasics plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void filterDispense(BlockDispenseEvent event) {
        AntiGlitchSettings settings = plugin.getSettings().getAntiGlitchSettings();
        Block block = event.getBlock();
        Material type = block.getType();
        boolean filterInventory = settings.isInventoryDupe() && (type == Material.DISPENSER || type == Material.DROPPER);
        boolean filterBonemeal = settings.isBonemealDispensers() && type == Material.DISPENSER;
        if (!filterInventory && !filterBonemeal) return;

        ItemStack outgoing = null;
        try {
            outgoing = event.getItem();
        } catch (NullPointerException ignored) {
            // Legacy Bukkit clones the stored stack, including when an event listener cleared it.
        }
        if (outgoing == null || (filterInventory && (outgoing.getType() == Material.AIR || outgoing.getAmount() <= 0))
                || (filterBonemeal && outgoing.getType() == Material.INK_SACK && outgoing.getDurability() == 15)) {
            event.setCancelled(true);
        }

        if (!filterInventory) return;
        BlockState state = block.getState();
        if (!(state instanceof InventoryHolder)) return;

        boolean needsCleanup = false;
        for (ItemStack source : ((InventoryHolder) state).getInventory()) {
            if (source == null || source.getType() == Material.AIR || source.getAmount() > 0) continue;

            // Legacy dispensers decrement the active slot before this event. Zero can be the
            // last valid item in flight. A negative source amount, however, is never valid.
            needsCleanup = true;
            if (source.getAmount() < 0) event.setCancelled(true);
        }
        if (needsCleanup && pendingCleanup.add(block)) {
            Bukkit.getScheduler().runTask(plugin, () -> clearMalformedSlots(block));
        }
    }

    private void clearMalformedSlots(Block block) {
        pendingCleanup.remove(block);
        if (!plugin.getSettings().getAntiGlitchSettings().isInventoryDupe()
                || !block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)) return;
        if (block.getType() != Material.DISPENSER && block.getType() != Material.DROPPER) return;
        BlockState state = block.getState();
        if (!(state instanceof InventoryHolder)) return;

        // Wait for the server to finish or revert the dispense before clearing invalid slots.
        Inventory inventory = ((InventoryHolder) state).getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack item = inventory.getItem(slot);
            if (item != null && item.getType() != Material.AIR && item.getAmount() <= 0) {
                inventory.clear(slot);
            }
        }
    }

}
