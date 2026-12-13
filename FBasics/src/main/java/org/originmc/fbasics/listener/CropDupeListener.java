/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.listener;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.originmc.fbasics.FBasics;
import org.originmc.fbasics.Perm;
import org.originmc.fbasics.settings.AntiGlitchSettings;
import org.originmc.fbasics.util.MessageUtils;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class CropDupeListener implements Listener {

    private final FBasics plugin;

    public CropDupeListener(FBasics plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(ignoreCancelled = true)
    public void denyCropDupe(BlockPlaceEvent event) {
        AntiGlitchSettings settings = plugin.getSettings().getAntiGlitchSettings();
        if (!settings.isCropDupe() || !event.canBuild()) return;
        Player player = event.getPlayer();
        if (player.hasPermission(Perm.AntiGlitch.CROP_DUPE)) return;

        if (event instanceof BlockMultiPlaceEvent) {
            List<BlockState> replacedStates = ((BlockMultiPlaceEvent) event).getReplacedBlockStates();
            Map<Block, Material> beforePlacement = new HashMap<>();
            for (BlockState replaced : replacedStates) {
                beforePlacement.put(replaced.getBlock(), replaced.getType());
            }
            for (Block block : beforePlacement.keySet()) {
                if (isRestricted(block, settings, beforePlacement)) {
                    deny(event, settings);
                    return;
                }
            }
        } else if (isRestricted(event.getBlockPlaced(), settings, Collections.emptyMap())) {
            deny(event, settings);
        }
    }

    private void deny(BlockPlaceEvent event, AntiGlitchSettings settings) {
        event.setCancelled(true);
        MessageUtils.sendMessage(event.getPlayer(), settings.getCropDupeMessage());
    }

    private boolean isRestricted(Block block, AntiGlitchSettings settings, Map<Block, Material> beforePlacement) {
        if (!containsMaterial(settings.getCropDupeDenyBlocks(), block.getType())) return false;
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -1; z <= 1; z++) {
                    if (x == 0 && y == 0 && z == 0) continue;
                    Block neighbor = block.getRelative(x, y, z);
                    Material material = beforePlacement.get(neighbor);
                    if (material == null) material = neighbor.getType();
                    if (containsMaterial(settings.getCropDupeCropBlocks(), material)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean containsMaterial(List<Material> configured, Material block) {
        Material kind = legacyItem(block);
        for (Material material : configured) {
            if (legacyItem(material) == kind) return true;
        }
        return false;
    }

    private Material legacyItem(Material material) {
        switch (material) {
            case WOODEN_DOOR: return Material.WOOD_DOOR;
            case IRON_DOOR_BLOCK: return Material.IRON_DOOR;
            case SPRUCE_DOOR: return Material.SPRUCE_DOOR_ITEM;
            case BIRCH_DOOR: return Material.BIRCH_DOOR_ITEM;
            case JUNGLE_DOOR: return Material.JUNGLE_DOOR_ITEM;
            case ACACIA_DOOR: return Material.ACACIA_DOOR_ITEM;
            case DARK_OAK_DOOR: return Material.DARK_OAK_DOOR_ITEM;
            case DIODE_BLOCK_OFF:
            case DIODE_BLOCK_ON: return Material.DIODE;
            case REDSTONE_COMPARATOR_OFF:
            case REDSTONE_COMPARATOR_ON: return Material.REDSTONE_COMPARATOR;
            case SUGAR_CANE_BLOCK: return Material.SUGAR_CANE;
            default: return material;
        }
    }

}
