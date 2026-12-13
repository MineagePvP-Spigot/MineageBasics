/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.settings;

import lombok.Data;
import org.bukkit.configuration.ConfigurationSection;
import org.originmc.fbasics.FBasics;

import java.util.ArrayList;
import java.util.List;

import static org.originmc.fbasics.util.SettingsUtils.invalid;
import static org.originmc.fbasics.util.SettingsUtils.readBoolean;
import static org.originmc.fbasics.util.SettingsUtils.readStrings;

@Data
public final class SafePromoteSettings implements ISettings {

    private static final String PREFIX = "safepromote-";

    private static final String ENABLED = PREFIX + "enabled";

    private static final String AUTOCOMPLETE = PREFIX + "autocomplete";

    private static final String FAILED_COMMANDS = PREFIX + "failed-commands";

    private static final String SUCCESS_COMMANDS = PREFIX + "success-commands";

    private final FBasics plugin;

    private ConfigurationSection configuration;

    private boolean enabled = false;

    private boolean autocomplete = false;

    private List<String> failedCommands = new ArrayList<>();

    private List<String> successCommands = new ArrayList<>();

    @Override
    public void load() {
        load(plugin.getConfig());
    }

    public void load(ConfigurationSection configuration) {
        this.configuration = configuration;
        enabled = readBoolean(configuration, ENABLED, false);
        autocomplete = readBoolean(configuration, AUTOCOMPLETE, false);
        failedCommands = readCommands(configuration, FAILED_COMMANDS);
        successCommands = readCommands(configuration, SUCCESS_COMMANDS);
    }

    private List<String> readCommands(ConfigurationSection section, String key) {
        List<String> commands = readStrings(section, key);
        for (int index = 0; index < commands.size(); index++) {
            String command = commands.get(index).trim();
            if (command.startsWith("/")) command = command.substring(1);
            if (command.isEmpty() || Character.isWhitespace(command.charAt(0))
                    || command.chars().anyMatch(Character::isISOControl)) {
                throw invalid(section, key + "[" + index + "]", "a single non-empty command");
            }
            commands.set(index, command);
        }
        return commands;
    }

}
