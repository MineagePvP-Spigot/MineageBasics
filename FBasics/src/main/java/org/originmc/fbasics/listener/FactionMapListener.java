/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.listener;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.originmc.fbasics.FBasics;
import org.originmc.fbasics.Perm;
import org.originmc.fbasics.settings.AntiGlitchSettings;

public final class FactionMapListener implements Listener {

    private final FBasics plugin;

    public FactionMapListener(FBasics plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(ignoreCancelled = true)
    public void denyMapExploit(PlayerMoveEvent event) {
        // Do nothing if this module is disabled.
        if (!settings().isFactionMap()) return;

        // Do nothing if player is not in a vehicle.
        Player player = event.getPlayer();
        if (!player.isInsideVehicle()) return;

        // Do nothing if player has permission.
        if (player.hasPermission(Perm.AntiGlitch.FACTION_MAP)) return;

        Location from = event.getFrom();
        Location to = event.getTo();
        if (from == null || to == null || from.getWorld() == null || from.getWorld() != to.getWorld()
                || to.distanceSquared(from) < 64.0) return;

        Location correction = from.clone();
        correction.setYaw(to.getYaw());
        correction.setPitch(to.getPitch());
        event.setTo(correction);
    }

    private AntiGlitchSettings settings() {
        return plugin.getSettings().getAntiGlitchSettings();
    }

}
