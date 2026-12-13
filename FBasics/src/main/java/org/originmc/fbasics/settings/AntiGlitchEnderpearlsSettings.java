/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.settings;

import lombok.Data;
import org.bukkit.configuration.ConfigurationSection;
import org.originmc.fbasics.FBasics;
import org.originmc.fbasics.entity.User;
import org.originmc.fbasics.factions.api.FactionsMode;
import org.originmc.fbasics.util.DurationUtils;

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
public final class AntiGlitchEnderpearlsSettings implements ISettings {

    private static final String PREFIX = "antiglitch-enderpearls-";

    private static final String DISABLE_WITHIN_BLOCK = PREFIX + "disable-within-block";

    private static final String DISABLE_WITHIN_BLOCK_MESSAGE = PREFIX + "disable-within-block-message";

    private static final String CORRECT_TELEPORT = PREFIX + "correct-teleport";

    private static final String COOLDOWN = PREFIX + "cooldown";

    private static final String COOLDOWN_MESSAGE = PREFIX + "cooldown-message";

    private static final String MULTIPLE_MESSAGE = PREFIX + "multiple-message";

    private static final String DOOR_COOLDOWN = PREFIX + "door-cooldown";

    private static final String FACTIONS = PREFIX + "factions";

    private static final String FACTIONS_MODE = PREFIX + "factions-mode";

    private static final String FACTIONS_MESSAGE = PREFIX + "factions-message";

    private final FBasics plugin;

    private ConfigurationSection configuration;

    private boolean disableWithinBlock = false;

    private String disableWithinBlockMessage = "";

    private boolean correctTeleport = false;

    private long cooldown = 0;

    private String cooldownMessage = "";

    private String multipleMessage = "";

    private long doorCooldown = 0;

    private List<String> factions = new ArrayList<>();

    private FactionsMode factionsMode = FactionsMode.BLACKLIST;

    private String factionsMessage = "";

    @Override
    public void load() {
        load(plugin.getConfig());
    }

    public void load(ConfigurationSection configuration) {
        this.configuration = configuration;
        disableWithinBlock = readBoolean(configuration, DISABLE_WITHIN_BLOCK, false);
        disableWithinBlockMessage = readString(configuration, DISABLE_WITHIN_BLOCK_MESSAGE, "");
        correctTeleport = readBoolean(configuration, CORRECT_TELEPORT, false);
        cooldown = readCooldown(configuration, COOLDOWN);
        cooldownMessage = readString(configuration, COOLDOWN_MESSAGE, "");
        multipleMessage = readString(configuration, MULTIPLE_MESSAGE, "");
        doorCooldown = readCooldown(configuration, DOOR_COOLDOWN);
        factions = readStrings(configuration, FACTIONS);
        try {
            factionsMode = FactionsMode.valueOf(readString(configuration, FACTIONS_MODE, "BLACKLIST").trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException failure) {
            throw invalid(configuration, FACTIONS_MODE, "BLACKLIST or WHITELIST");
        }
        factionsMessage = readString(configuration, FACTIONS_MESSAGE, "");
    }

    private long readCooldown(ConfigurationSection configuration, String key) {
        int seconds = readInteger(configuration, key, 0);
        if (seconds < -1) throw invalid(configuration, key, "-1, 0, or a positive number of seconds");
        return SECONDS.toMillis(seconds);
    }

    public long getRemainingCooldown(User user) {
        long remaining = 0;
        if (cooldown > 0) {
            remaining = Math.max(remaining, DurationUtils.calculateRemaining(user.getEnderpearlCooldown()));
        }
        if (doorCooldown > 0) {
            remaining = Math.max(remaining, DurationUtils.calculateRemaining(user.getEnderpearlDoorCooldown()));
        }
        return remaining;
    }

}
