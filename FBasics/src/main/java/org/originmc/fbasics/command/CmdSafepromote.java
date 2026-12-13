/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.command;

import net.milkbowl.vault.permission.Permission;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.originmc.fbasics.FBasics;
import org.originmc.fbasics.PluginLanguage;
import org.originmc.fbasics.settings.SafePromoteSettings;

import java.util.List;
import java.util.logging.Level;

public final class CmdSafepromote extends CommandExecutor {

    private final FBasics plugin;

    private final SafePromoteSettings settings;

    public CmdSafepromote(FBasics plugin, CommandSender sender, String[] args, String permission) {
        super(plugin, sender, args, permission);
        this.plugin = plugin;
        settings = plugin.getSettings().getSafePromoteSettings();
    }

    @Override
    public boolean perform() {
        // Do nothing if this module is not enabled.
        if (!settings.isEnabled()) return false;
        PluginLanguage language = plugin.getLanguage();

        // Do nothing if not enough arguments were found.
        if (getArgs().length != 4) {
            language.sendUnprefixed(getSender(), "safe-promote.usage");
            return true;
        }

        // Do nothing if Vault permissions are not loaded.
        Permission permissions = plugin.getPermissions();
        if (permissions == null || !permissions.hasGroupSupport()) {
            language.send(getSender(), "safe-promote.vault-unavailable");
            return true;
        }

        // Attempt to find the player.
        String name = getArgs()[1];
        Player player = Bukkit.getPlayerExact(name);
        if (player == null && settings.isAutocomplete()) {
            List<Player> matches = Bukkit.matchPlayer(name);
            if (matches.size() > 1) {
                language.send(getSender(), "safe-promote.ambiguous-player", "{name}", name);
                return true;
            }
            if (matches.size() == 1) {
                player = matches.get(0);
            }
        }
        if (player == null) {
            language.sendUnprefixed(getSender(), "safe-promote.invalid-player", "{name}", name);
            return true;
        }

        boolean matchedGroup;
        try {
            matchedGroup = permissions.playerInGroup(player, getArgs()[2]);
        } catch (RuntimeException failure) {
            plugin.getLogger().log(Level.WARNING, "Safe Promote could not verify the group for " + player.getName(), failure);
            language.send(getSender(), "safe-promote.group-verification-failed");
            return true;
        }
        List<String> commands = matchedGroup ? settings.getSuccessCommands() : settings.getFailedCommands();
        String action = matchedGroup ? "promotion" : "fallback";
        if (!matchedGroup) {
            language.send(getSender(), "safe-promote.group-mismatch", "{old-group}", getArgs()[2]);
        }
        if (commands.isEmpty()) {
            language.send(getSender(), "safe-promote.no-commands", "{action}", action);
            return true;
        }

        // A missing rank command should also prevent any subsequent success notification from being sent.
        for (int index = 0; index < commands.size(); index++) {
            String command = commands.get(index)
                    .replace("{name}", player.getName())
                    .replace("{old_group}", getArgs()[2])
                    .replace("{new_group}", getArgs()[3]);
            boolean dispatched;
            try {
                String label = command.split(" ", 2)[0];
                PluginCommand target = Bukkit.getPluginCommand(label);
                dispatched = (target == null || (target.getPlugin().isEnabled() && target.testPermission(getSender())))
                        && Bukkit.dispatchCommand(getSender(), command);
            } catch (RuntimeException failure) {
                plugin.getLogger().log(Level.WARNING, "Safe Promote could not dispatch " + action + " action " + (index + 1), failure);
                dispatched = false;
            }
            if (!dispatched) {
                language.send(getSender(), "safe-promote.dispatch-failed",
                        "{action}", action, "{number}", Integer.toString(index + 1));
                return true;
            }
        }
        language.send(getSender(), commands.size() == 1 ? "safe-promote.dispatched-single" : "safe-promote.dispatched-multiple",
                "{count}", Integer.toString(commands.size()), "{action}", action);
        return true;
    }

}
