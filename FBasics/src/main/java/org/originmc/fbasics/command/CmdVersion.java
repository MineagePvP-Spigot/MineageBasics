/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.command;

import org.bukkit.command.CommandSender;
import org.originmc.fbasics.FBasics;

public final class CmdVersion extends CommandExecutor {

    public CmdVersion(FBasics plugin, CommandSender sender, String[] args, String permission) {
        super(plugin, sender, args, permission);
    }

    @Override
    public boolean perform() {
        getPlugin().getLanguage().sendUnprefixed(getSender(), "version.message",
                "{version}", getPlugin().getDescription().getVersion());
        return true;
    }
}
