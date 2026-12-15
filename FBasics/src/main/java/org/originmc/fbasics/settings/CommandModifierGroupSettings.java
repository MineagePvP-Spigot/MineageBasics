/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-15. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.settings;

import lombok.Data;
import lombok.ToString;
import lombok.EqualsAndHashCode;
import org.bukkit.configuration.ConfigurationSection;
import org.originmc.fbasics.FBasics;
import org.originmc.fbasics.factions.api.FactionsMode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.originmc.fbasics.util.SettingsUtils.invalid;
import static org.originmc.fbasics.util.SettingsUtils.readBoolean;
import static org.originmc.fbasics.util.SettingsUtils.readInteger;
import static org.originmc.fbasics.util.SettingsUtils.readString;
import static org.originmc.fbasics.util.SettingsUtils.readStrings;

@Data
@EqualsAndHashCode(exclude = "predecessors")
@ToString(exclude = "predecessors")
public class CommandModifierGroupSettings implements ISettings {

    private static final String ALIAS = "alias";

    private static final String COOLDOWN = "cooldown";

    private static final String WARMUP = "warmup";

    private static final String WARMUP_CANCEL_ON_DAMAGE = "warmup-cancel-on-damage";

    private static final String WARMUP_CANCEL_ON_MOVE = "warmup-cancel-on-move";

    private static final String PRICE = "price";

    private static final String PERMISSION = "permission";

    private static final String PERMISSION_MESSAGE = "permission-message";

    private static final String MESSAGE = "message";

    private static final String FACTIONS = "factions";

    private static final String FACTIONS_MODE = "factions-mode";

    private final FBasics plugin;

    private final String group;

    private final String path;

    private ConfigurationSection configuration;

    private CommandModifierGroupSettings[] predecessors = new CommandModifierGroupSettings[]{this};

    private String alias = "";

    private long cooldown = 0;

    private long warmup = 0;

    private boolean warmupCancelOnDamage = false;

    private boolean warmupCancelOnMove = false;

    private double price = 0.0;

    private String permission = "";

    private String permissionMessage = "";

    private String message = "";

    private List<String> factions = new ArrayList<>();

    private FactionsMode factionsMode = FactionsMode.BLACKLIST;

    @Override
    public void load() {
        load(plugin.getConfig().getConfigurationSection(path));
    }

    public void load(ConfigurationSection section) {
        if (section == null) {
            throw new IllegalArgumentException(path + " must be a mapping");
        }
        configuration = section;

        // Load all configuration settings that have actually been defined.
        for (CommandModifierGroupSettings predecessor : predecessors) {
            ConfigurationSection configuration = predecessor.getConfiguration();
            if (configuration.contains(ALIAS)) {
                alias = readString(configuration, ALIAS, "");
                if (!alias.isEmpty() && (alias.length() < 2 || alias.charAt(0) != '/'
                        || Character.isWhitespace(alias.charAt(1)) || alias.chars().anyMatch(Character::isISOControl))) {
                    throw invalid(configuration, ALIAS, "empty text or a single command beginning with /");
                }
            }

            if (configuration.contains(COOLDOWN)) {
                cooldown = readDuration(configuration, COOLDOWN);
            }

            if (configuration.contains(WARMUP)) {
                warmup = readDuration(configuration, WARMUP);
            }

            if (configuration.contains(WARMUP_CANCEL_ON_DAMAGE)) {
                warmupCancelOnDamage = readBoolean(configuration, WARMUP_CANCEL_ON_DAMAGE, false);
            }

            if (configuration.contains(WARMUP_CANCEL_ON_MOVE)) {
                warmupCancelOnMove = readBoolean(configuration, WARMUP_CANCEL_ON_MOVE, false);
            }

            if (configuration.contains(PRICE)) {
                Object value = configuration.get(PRICE);
                if (!(value instanceof Number)) throw invalid(configuration, PRICE, "a finite non-negative number");
                price = ((Number) value).doubleValue();
                if (!Double.isFinite(price) || price < 0) throw invalid(configuration, PRICE, "a finite non-negative number");
            }

            if (configuration.contains(PERMISSION)) {
                permission = readString(configuration, PERMISSION, "");
            }

            if (configuration.contains(PERMISSION_MESSAGE)) {
                permissionMessage = readString(configuration, PERMISSION_MESSAGE, "");
            }

            if (configuration.contains(MESSAGE)) {
                message = readString(configuration, MESSAGE, "");
            }

            if (configuration.contains(FACTIONS)) {
                factions = readStrings(configuration, FACTIONS);
            }

            if (configuration.contains(FACTIONS_MODE)) {
                String mode = readString(configuration, FACTIONS_MODE, "").trim().toUpperCase(Locale.ROOT);
                factionsMode = FactionsMode.getFactionsMode(mode, null);
                if (factionsMode == null) throw invalid(configuration, FACTIONS_MODE, "BLACKLIST or WHITELIST");
            }
        }
    }

    private long readDuration(ConfigurationSection section, String key) {
        int seconds = readInteger(section, key, 0);
        if (seconds < 0) throw invalid(section, key, "a non-negative integer");
        return SECONDS.toMillis(seconds);
    }

}
