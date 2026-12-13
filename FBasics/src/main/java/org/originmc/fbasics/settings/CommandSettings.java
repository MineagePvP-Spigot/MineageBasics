/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.settings;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.SetMultimap;
import lombok.Data;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.event.EventPriority;
import org.originmc.fbasics.FBasics;

import java.util.Locale;

import static org.originmc.fbasics.util.SettingsUtils.readBoolean;
import static org.originmc.fbasics.util.SettingsUtils.readString;

@Data
public final class CommandSettings implements ISettings {

    private static final String PREFIX = "commands-";

    private static final String ENABLED = PREFIX + "enabled";

    private static final String PAID_MESSAGE = PREFIX + "paid-message";

    private static final String CANNOT_AFFORD_MESSAGE = PREFIX + "cannot-afford-message";

    private static final String COOLDOWN_MESSAGE = PREFIX + "cooldown-message";

    private static final String WARMUP_START_MESSAGE = PREFIX + "warmup-start-message";

    private static final String WARMUP_DUPLICATE_MESSAGE = PREFIX + "warmup-duplicate-message";

    private static final String WARMUP_FAILED_MESSAGE = PREFIX + "warmup-failed-message";

    private static final String FACTION_MESSAGE = PREFIX + "faction-message";

    private static final String MODIFIERS = PREFIX + "modifiers";

    private final FBasics plugin;

    private ConfigurationSection configuration;

    private boolean enabled = false;

    private String paidMessage = "";

    private String cannotAffordMessage = "";

    private String cooldownMessage = "";

    private String warmupStartMessage = "";

    private String warmupDuplicateMessage = "";

    private String warmupFailedMessage = "";

    private String factionMessage = "";

    private SetMultimap<EventPriority, CommandModifierSettings> modifiers = LinkedHashMultimap.create();

    @Override
    public void load() {
        load(plugin.getConfig());
    }

    public void load(ConfigurationSection configuration) {
        SetMultimap<EventPriority, CommandModifierSettings> parsed = LinkedHashMultimap.create();
        ConfigurationSection section = configuration.getConfigurationSection(MODIFIERS);
        if (section == null && configuration.contains(MODIFIERS)) {
            throw new IllegalArgumentException(MODIFIERS + " must be a mapping");
        }
        if (section != null) {
            for (String modifierName : section.getKeys(false)) {
                ConfigurationSection definition = section.getConfigurationSection(modifierName);
                if (definition == null) {
                    throw new IllegalArgumentException(MODIFIERS + "." + modifierName + " must be a mapping");
                }
                EventPriority priority;
                String priorityName = readString(definition, "priority", "NORMAL");
                try {
                    priority = EventPriority.valueOf(priorityName.trim().toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException(definition.getCurrentPath() + ".priority is invalid", e);
                }
                CommandModifierSettings modifier = new CommandModifierSettings(plugin, definition.getCurrentPath(), modifierName);
                modifier.load(definition);
                parsed.put(priority, modifier);
            }
        }

        this.configuration = configuration;
        enabled = readBoolean(configuration, ENABLED, false);
        paidMessage = readString(configuration, PAID_MESSAGE, "");
        cannotAffordMessage = readString(configuration, CANNOT_AFFORD_MESSAGE, "");
        cooldownMessage = readString(configuration, COOLDOWN_MESSAGE, "");
        warmupStartMessage = readString(configuration, WARMUP_START_MESSAGE, "");
        warmupDuplicateMessage = readString(configuration, WARMUP_DUPLICATE_MESSAGE, "");
        warmupFailedMessage = readString(configuration, WARMUP_FAILED_MESSAGE, "");
        factionMessage = readString(configuration, FACTION_MESSAGE, "");

        modifiers = parsed;
    }

}
