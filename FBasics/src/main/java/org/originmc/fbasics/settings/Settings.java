/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.settings;

import lombok.Data;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.originmc.fbasics.FBasics;
import org.originmc.fbasics.factions.api.FactionsVersion;
import org.originmc.fbasics.task.CleanDatabaseTask;
import org.originmc.fbasics.task.SaveDatabaseTask;

@Data
public final class Settings implements ISettings {

    private static final String CONFIG_VERSION = "config-version";

    private static final String DATABASE_CLEAN = "database-clean";

    private static final String DATABASE_SAVE = "database-save";

    private static final String FACTIONS_VERSION = "factions-version";

    private static final String UPDATE_CONFIG = "update-config";

    private final FBasics plugin;

    private final AntiGlitchSettings antiGlitchSettings;

    private final AntiLooterSettings antiLooterSettings;

    private final CommandSettings commandSettings;

    private final SafePromoteSettings safePromoteSettings;

    private final WildernessSettings wildernessSettings;

    private ConfigurationSection configuration;

    private int configVersion = 0;

    private long databaseClean = 0;

    private long databaseSave = 0;

    private FactionsVersion factionsVersion;

    private boolean updateConfig = false;

    private int cleanDatabaseTaskId = 0;

    private int saveDatabaseTaskId = 0;

    public Settings(FBasics plugin) {
        this.plugin = plugin;
        antiGlitchSettings = new AntiGlitchSettings(plugin);
        antiLooterSettings = new AntiLooterSettings(plugin);
        commandSettings = new CommandSettings(plugin);
        safePromoteSettings = new SafePromoteSettings(plugin);
        wildernessSettings = new WildernessSettings(plugin);
    }

    @Override
    public void load() {
        load(plugin.getConfig());
    }

    public void load(ConfigurationSection configuration) {
        this.configuration = configuration;
        configVersion = configuration.getInt(CONFIG_VERSION, 0);
        databaseClean = interval(configuration, DATABASE_CLEAN);
        databaseSave = interval(configuration, DATABASE_SAVE);
        if (!configuration.isString(FACTIONS_VERSION)) {
            throw new IllegalArgumentException("factions-version must be a supported version, auto, or none");
        }
        factionsVersion = FactionsVersion.parse(configuration.getString(FACTIONS_VERSION));
        updateConfig = configuration.getBoolean(UPDATE_CONFIG, false);
        antiGlitchSettings.load(configuration);
        antiLooterSettings.load(configuration);
        commandSettings.load(configuration);
        safePromoteSettings.load(configuration);
        wildernessSettings.load(configuration);
    }

    private long interval(ConfigurationSection configuration, String key) {
        if (!configuration.isInt(key) || configuration.getInt(key) < -1) {
            throw new IllegalArgumentException(key + " must be a positive interval in seconds, 0, or -1");
        }
        return configuration.getInt(key) * 20L;
    }

    public void startTasks() {
        antiGlitchSettings.startTasks();
        if (databaseClean > 0) {
            cleanDatabaseTaskId = Bukkit.getScheduler().runTaskTimer(plugin,
                    new CleanDatabaseTask(plugin), databaseClean, databaseClean).getTaskId();
        }
        if (databaseSave > 0) {
            saveDatabaseTaskId = Bukkit.getScheduler().runTaskTimer(plugin,
                    new SaveDatabaseTask(plugin), databaseSave, databaseSave).getTaskId();
        }
    }

    public void stopTasks() {
        antiGlitchSettings.stopTasks();
        if (cleanDatabaseTaskId != 0) {
            Bukkit.getScheduler().cancelTask(cleanDatabaseTaskId);
            cleanDatabaseTaskId = 0;
        }
        if (saveDatabaseTaskId != 0) {
            Bukkit.getScheduler().cancelTask(saveDatabaseTaskId);
            saveDatabaseTaskId = 0;
        }
    }

}
