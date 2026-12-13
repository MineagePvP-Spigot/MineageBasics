/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.command;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.originmc.fbasics.FBasics;
import org.originmc.fbasics.settings.WildernessSettings;
import org.originmc.fbasics.settings.WildernessWorldSettings;
import org.originmc.fbasics.task.WildernessSearchQueue;
import org.originmc.fbasics.util.MessageUtils;

public final class CmdWilderness extends CommandExecutor {

    private final FBasics plugin;

    private final WildernessSettings settings;
    private final WildernessSearchQueue.TeleportAction teleport;

    public CmdWilderness(FBasics plugin, CommandSender sender, String[] args, String permission) {
        this(plugin, sender, args, permission, null);
    }

    public CmdWilderness(FBasics plugin, CommandSender sender, String[] args, String permission,
                         WildernessSearchQueue.TeleportAction teleport) {
        super(plugin, sender, args, permission);
        this.plugin = plugin;
        settings = plugin.getSettings().getWildernessSettings();
        this.teleport = teleport;
        setRequiresPlayer(true);
    }

    @Override
    public boolean perform() {
        // Do nothing if this module is not enabled.
        if (!settings.isEnabled()) return false;

        // Attempt to locate the destination world and the wilderness settings for this world.
        Player player = (Player) getSender();
        World world = null;
        WildernessWorldSettings worldSettings = null;
        if (settings.getWorlds().containsKey(player.getWorld().getName())) {
            world = player.getWorld();
            worldSettings = settings.getWorlds().get(world.getName());
        }

        if (world == null && !settings.getDefaultWorld().equalsIgnoreCase("none")) {
            world = Bukkit.getWorld(settings.getDefaultWorld());
            if (world != null) {
                worldSettings = settings.getWorlds().get(world.getName());
            }
        }

        // Do nothing if the world is null or the settings denies world change.
        if (world == null || worldSettings == null) {
            MessageUtils.sendMessage(player, settings.getWorldMessage());
            return true;
        }

        if (settings.getFactionsRadius() >= 0 && !plugin.isFactionsAvailableForWilderness()) {
            MessageUtils.sendMessage(player, settings.getAttemptsMessage()
                    .replace("{attempts}", String.valueOf(settings.getAttempts())));
            return true;
        }

        WildernessSearchQueue queue = plugin.getWildernessSearchQueue();
        boolean started = teleport == null ? queue.start(player, world, worldSettings)
                : queue.start(player, world, worldSettings, teleport);
        if (!started) {
            MessageUtils.sendMessage(player, plugin.getSettings().getCommandSettings().getWarmupDuplicateMessage());
        }
        return true;
    }

}
