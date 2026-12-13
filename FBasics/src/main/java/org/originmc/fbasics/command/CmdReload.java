/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.command;

import org.bukkit.command.CommandSender;
import org.bukkit.configuration.InvalidConfigurationException;
import org.originmc.fbasics.FBasics;
import org.originmc.fbasics.PluginLanguage;

import java.io.IOException;

public final class CmdReload extends CommandExecutor {

    public CmdReload(FBasics plugin, CommandSender sender, String[] args, String permission) {
        super(plugin, sender, args, permission);
    }

    @Override
    public boolean perform() {
        try {
            getPlugin().reloadSettings();
            getPlugin().getLanguage().send(getSender(), "reload.success");
        } catch (IOException | InvalidConfigurationException | IllegalArgumentException failure) {
            PluginLanguage language = getPlugin().getLanguage();
            String details = failure.getMessage();
            getPlugin().getLogger().warning("Could not reload MineageBasics: " + details);
            String reason = details == null ? language.text("reload.reason-unavailable") : details.split("\\r?\\n", 2)[0];
            language.send(getSender(), "reload.failed", "{reason}", reason);
        }
        return true;
    }

}
