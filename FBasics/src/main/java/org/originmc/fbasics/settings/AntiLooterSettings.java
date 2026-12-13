/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.settings;

import lombok.Data;
import org.bukkit.configuration.ConfigurationSection;
import org.originmc.fbasics.FBasics;

import static java.util.concurrent.TimeUnit.SECONDS;

import static org.originmc.fbasics.util.SettingsUtils.invalid;
import static org.originmc.fbasics.util.SettingsUtils.readBoolean;
import static org.originmc.fbasics.util.SettingsUtils.readInteger;
import static org.originmc.fbasics.util.SettingsUtils.readString;

@Data
public final class AntiLooterSettings implements ISettings {

    private static final String PREFIX = "antilooter-";

    private static final String ENABLED = PREFIX + "enabled";

    private static final String DURATION = PREFIX + "duration";

    private static final String DROPPED_MESSAGE = PREFIX + "dropped-message";

    private static final String PROTECTED_MESSAGE = PREFIX + "protected-message";

    private final FBasics plugin;

    private ConfigurationSection configuration;

    private boolean enabled = false;

    private long duration = 0;

    private String droppedMessage = "";

    private String protectedMessage = "";

    @Override
    public void load() {
        load(plugin.getConfig());
    }

    public void load(ConfigurationSection configuration) {
        this.configuration = configuration;
        enabled = readBoolean(configuration, ENABLED, false);
        int seconds = readInteger(configuration, DURATION, 0);
        if (seconds < 0) throw invalid(configuration, DURATION, "a non-negative number of seconds");
        duration = SECONDS.toMillis(seconds);
        droppedMessage = readString(configuration, DROPPED_MESSAGE, "");
        protectedMessage = readString(configuration, PROTECTED_MESSAGE, "");
    }

}
