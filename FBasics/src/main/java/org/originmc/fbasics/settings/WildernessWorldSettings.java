/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.settings;

import lombok.Data;
import org.bukkit.configuration.ConfigurationSection;
import org.originmc.fbasics.FBasics;

import static org.originmc.fbasics.util.SettingsUtils.readInteger;

@Data
public final class WildernessWorldSettings implements ISettings {

    private static final String CENTER_X = "center-x";

    private static final String CENTER_Z = "center-z";

    private static final String RANGE = "range";

    private final FBasics plugin;

    private final String path;

    private ConfigurationSection configuration;

    private int centerX = 0;

    private int centerZ = 0;

    private int range = 0;

    @Override
    public void load() {
        load(plugin.getConfig().getConfigurationSection(path));
    }

    public void load(ConfigurationSection configuration) {
        if (configuration == null) {
            throw new IllegalArgumentException(path + " must be a section");
        }
        this.configuration = configuration;
        centerX = readInteger(configuration, CENTER_X, 0);
        centerZ = readInteger(configuration, CENTER_Z, 0);
        range = readInteger(configuration, RANGE, 0);
        if (range < 1) {
            throw new IllegalArgumentException(path + "." + RANGE + " must be a positive integer");
        }
    }

}
