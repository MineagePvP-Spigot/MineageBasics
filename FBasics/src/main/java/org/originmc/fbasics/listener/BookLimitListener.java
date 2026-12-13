/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.listener;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerEditBookEvent;
import org.originmc.fbasics.FBasics;
import org.originmc.fbasics.Perm;
import org.originmc.fbasics.settings.AntiGlitchSettings;

import static org.originmc.fbasics.util.MessageUtils.sendMessage;

public final class BookLimitListener implements Listener {

    private final FBasics plugin;

    public BookLimitListener(FBasics plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void limitPageCount(PlayerEditBookEvent event) {
        // Do nothing if player has permission.
        Player player = event.getPlayer();
        if (player.hasPermission(Perm.AntiGlitch.BOOK_LIMIT)) return;

        AntiGlitchSettings settings = plugin.getSettings().getAntiGlitchSettings();
        int limit = settings.getBookLimit();
        if (event.getNewBookMeta().getPageCount() <= limit) return;

        event.setCancelled(true);
        sendMessage(player, settings.getBookLimitMessage().replace("{limit}", Integer.toString(limit)));
    }

}
