/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.settings;

import lombok.Data;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.originmc.fbasics.FBasics;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static org.originmc.fbasics.util.SettingsUtils.readBoolean;
import static org.originmc.fbasics.util.SettingsUtils.readInteger;
import static org.originmc.fbasics.util.SettingsUtils.readMaterials;
import static org.originmc.fbasics.util.SettingsUtils.readString;

@Data
public final class WildernessSettings implements ISettings {

    private static final String PREFIX = "wilderness-";

    private static final String ENABLED = PREFIX + "enabled";

    private static final String ATTEMPTS = PREFIX + "attempts";

    private static final String FACTIONS_RADIUS = PREFIX + "factions-radius";

    private static final String DEFAULT_WORLD = PREFIX + "default-world";

    private static final String SEARCH_MESSAGE = PREFIX + "search-message";

    private static final String SUCCESS_MESSAGE = PREFIX + "success-message";

    private static final String ATTEMPTS_MESSAGE = PREFIX + "attempts-message";

    private static final String WORLD_MESSAGE = PREFIX + "world-message";

    private static final String DENIED_BLOCKS = PREFIX + "denied-blocks";

    private static final String WORLDS = PREFIX + "worlds";

    private final FBasics plugin;

    private ConfigurationSection configuration;

    private boolean enabled = false;

    private int attempts = 0;

    private int factionsRadius = 0;

    private String defaultWorld = "";

    private String searchMessage = "";

    private String successMessage = "";

    private String attemptsMessage = "";

    private String worldMessage = "";

    private List<Material> deniedBlocks = new ArrayList<>();

    private HashMap<String, WildernessWorldSettings> worlds = new HashMap<>();

    @Override
    public void load() {
        load(plugin.getConfig());
    }

    public void load(ConfigurationSection configuration) {
        this.configuration = configuration;
        enabled = readBoolean(configuration, ENABLED, false);
        attempts = readInteger(configuration, ATTEMPTS, 0);
        factionsRadius = readInteger(configuration, FACTIONS_RADIUS, 0);
        defaultWorld = readString(configuration, DEFAULT_WORLD, "");
        searchMessage = readString(configuration, SEARCH_MESSAGE, "");
        successMessage = readString(configuration, SUCCESS_MESSAGE, "");
        attemptsMessage = readString(configuration, ATTEMPTS_MESSAGE, "");
        worldMessage = readString(configuration, WORLD_MESSAGE, "");
        deniedBlocks = readMaterials(configuration, DENIED_BLOCKS);
        worlds.clear();

        if (enabled && attempts < 1) {
            throw new IllegalArgumentException(ATTEMPTS + " must be a positive integer");
        }
        if (factionsRadius < -1) {
            throw new IllegalArgumentException(FACTIONS_RADIUS + " must be -1 or a non-negative integer");
        }

        if (configuration.contains(WORLDS)) {
            ConfigurationSection worldsSection = configuration.getConfigurationSection(WORLDS);
            if (worldsSection == null) {
                throw new IllegalArgumentException(WORLDS + " must be a section of world names");
            }
            for (String worldName : worldsSection.getKeys(false)) {
                String path = WORLDS + "." + worldName;
                WildernessWorldSettings world = new WildernessWorldSettings(plugin, path);
                world.load(worldsSection.getConfigurationSection(worldName));
                worlds.put(worldName, world);
            }
        }
    }

}
