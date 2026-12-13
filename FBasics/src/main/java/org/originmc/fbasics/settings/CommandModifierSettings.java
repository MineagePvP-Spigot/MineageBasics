/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.settings;

import lombok.Data;
import lombok.EqualsAndHashCode;
import org.bukkit.configuration.ConfigurationSection;
import org.originmc.fbasics.FBasics;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

@Data
@EqualsAndHashCode(callSuper = true)
public final class CommandModifierSettings extends CommandModifierGroupSettings implements ISettings {

    private static final String REGEX = "regex";

    private static final String GROUPS = "groups";

    private final String name;

    private Pattern regex = Pattern.compile("");

    private Map<String, CommandModifierGroupSettings> groups = new LinkedHashMap<>();

    public CommandModifierSettings(FBasics plugin, String path, String name) {
        super(plugin, null, path);
        this.name = name;
    }

    @Override
    public void load() {
        load(getPlugin().getConfig().getConfigurationSection(getPath()));
    }

    @Override
    public void load(ConfigurationSection configuration) {
        super.load(configuration);
        if (!configuration.isString(REGEX) || configuration.getString(REGEX).isEmpty()) {
            throw new IllegalArgumentException(getPath() + ".regex must be a nonempty pattern");
        }
        try {
            regex = Pattern.compile(configuration.getString(REGEX));
        } catch (PatternSyntaxException e) {
            throw new IllegalArgumentException(getPath() + ".regex: " + e.getDescription(), e);
        }

        final ConfigurationSection definitions = configuration.getConfigurationSection(GROUPS);
        if (definitions == null && configuration.contains(GROUPS)) {
            throw new IllegalArgumentException(getPath() + "." + GROUPS + " must be a mapping");
        }
        Map<String, CommandModifierGroupSettings> parsed = new LinkedHashMap<>();
        if (definitions != null) {
            ArrayList<String> names = new ArrayList<>(definitions.getKeys(false));
            for (String name : names) {
                ConfigurationSection definition = definitions.getConfigurationSection(name);
                if (definition == null || (definition.contains("weight") && !definition.isInt("weight"))) {
                    throw new IllegalArgumentException(definitions.getCurrentPath() + "." + name
                            + " must be a mapping with a numeric weight");
                }
            }
            Collections.sort(names, new Comparator<String>() {
                @Override
                public int compare(String first, String second) {
                    return Integer.compare(definitions.getInt(first + ".weight"), definitions.getInt(second + ".weight"));
                }
            });

            for (String name : names) {
                String key = name.toLowerCase(Locale.ROOT);
                ConfigurationSection definition = definitions.getConfigurationSection(name);
                if (parsed.containsKey(key)) {
                    throw new IllegalArgumentException(definition.getCurrentPath() + " duplicates another group name");
                }
                CommandModifierGroupSettings group = new CommandModifierGroupSettings(getPlugin(), key, definition.getCurrentPath());
                ArrayList<CommandModifierGroupSettings> inherited = new ArrayList<>();
                inherited.add(this);
                for (CommandModifierGroupSettings lower : parsed.values()) {
                    if (lower.getConfiguration().getInt("weight") < definition.getInt("weight")) {
                        inherited.add(lower);
                    }
                }
                inherited.add(group);
                group.setPredecessors(inherited.toArray(new CommandModifierGroupSettings[inherited.size()]));
                group.load(definition);
                parsed.put(key, group);
            }
        }
        groups = parsed;
    }

}
