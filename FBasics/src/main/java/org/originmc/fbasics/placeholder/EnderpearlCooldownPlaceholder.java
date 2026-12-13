/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.placeholder;

import be.maximvdw.placeholderapi.PlaceholderAPI;
import be.maximvdw.placeholderapi.PlaceholderReplaceEvent;
import be.maximvdw.placeholderapi.PlaceholderReplacer;
import org.bukkit.entity.Player;
import org.originmc.fbasics.FBasics;
import org.originmc.fbasics.entity.User;

import java.util.Locale;

public final class EnderpearlCooldownPlaceholder implements PlaceholderReplacer {

    private final FBasics plugin;

    public EnderpearlCooldownPlaceholder(FBasics plugin) {
        this.plugin = plugin;
        PlaceholderAPI.registerPlaceholder(plugin, "fbasics_enderpearl_cooldown", this);
    }

    @Override
    public String onPlaceholderReplace(PlaceholderReplaceEvent event) {
        Player player = event.getPlayer();
        if (player == null) return "Inactive";

        User user = plugin.getUsers().get(player.getUniqueId());
        if (user == null) return "Inactive";

        long remaining = plugin.getSettings().getAntiGlitchSettings().getEnderpearls().getRemainingCooldown(user);
        if (remaining == 0) return "Inactive";

        return String.format(Locale.ROOT, "%.1f", remaining / 1000.0);
    }

}
