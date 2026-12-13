/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.listener;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.entity.FallingBlock;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.originmc.fbasics.FBasics;

import static org.originmc.fbasics.util.BukkitUtils.LEGACY_WORLD_BORDER_LIMIT;

public final class BorderFallingEntitiesListener implements Listener {

    private static final String BYPASS = "fbasics.antiglitch.border-falling-entities";

    private final FBasics plugin;

    public BorderFallingEntitiesListener(FBasics plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void denyPlacement(BlockPlaceEvent event) {
        if (!plugin.getSettings().getAntiGlitchSettings().isBorderFallingEntities()) return;
        if (event.getPlayer().hasPermission(BYPASS)) return;

        Block block = event.getBlockPlaced();
        Material material = block.getType();
        if ((material.hasGravity() || material == Material.DRAGON_EGG) && isOutsideBorder(block)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void denyLanding(EntityChangeBlockEvent event) {
        if (!plugin.getSettings().getAntiGlitchSettings().isBorderFallingEntities()) return;

        if (event.getEntity() instanceof FallingBlock && event.getTo() != Material.AIR && isOutsideBorder(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    private boolean isOutsideBorder(Block block) {
        WorldBorder border = block.getWorld().getWorldBorder();
        Location center = border.getCenter();
        double radius = border.getSize() / 2.0;
        return block.getX() < Math.max(-LEGACY_WORLD_BORDER_LIMIT, center.getX() - radius)
                || block.getX() + 1.0 > Math.min(LEGACY_WORLD_BORDER_LIMIT, center.getX() + radius)
                || block.getZ() < Math.max(-LEGACY_WORLD_BORDER_LIMIT, center.getZ() - radius)
                || block.getZ() + 1.0 > Math.min(LEGACY_WORLD_BORDER_LIMIT, center.getZ() + radius);
    }
}
