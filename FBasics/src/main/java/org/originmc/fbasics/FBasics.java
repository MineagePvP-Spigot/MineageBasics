/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics;

import be.maximvdw.placeholderapi.PlaceholderAPI;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.permission.Permission;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.originmc.fbasics.command.CommandType;
import org.originmc.fbasics.entity.CommandModifier;
import org.originmc.fbasics.entity.User;
import org.originmc.fbasics.factions.api.IFactionsHook;
import org.originmc.fbasics.listener.AntiPhaseListener;
import org.originmc.fbasics.listener.AntilooterListener;
import org.originmc.fbasics.listener.BookLimitListener;
import org.originmc.fbasics.listener.BorderFallingEntitiesListener;
import org.originmc.fbasics.listener.CommandListener;
import org.originmc.fbasics.listener.CropDupeListener;
import org.originmc.fbasics.listener.DismountListener;
import org.originmc.fbasics.listener.DispenserListener;
import org.originmc.fbasics.listener.EnderpearlListener;
import org.originmc.fbasics.listener.FactionMapListener;
import org.originmc.fbasics.listener.InventoryDupeListener;
import org.originmc.fbasics.listener.McMMOMiningListener;
import org.originmc.fbasics.listener.NetherRoofListener;
import org.originmc.fbasics.placeholder.EnderpearlCooldownPlaceholder;
import org.originmc.fbasics.settings.Settings;
import org.originmc.fbasics.task.WildernessSearchQueue;

import java.io.IOException;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.logging.Level;

import static org.originmc.fbasics.util.DurationUtils.calculateRemaining;

public final class FBasics extends JavaPlugin {

    private final WildernessSearchQueue wildernessSearchQueue = new WildernessSearchQueue(this);
    private final ConcurrentMap<UUID, User> users = new ConcurrentHashMap<>();

    private UserDatabase database;

    private FactionsSupport factions;
    private FileConfiguration activeConfiguration;
    private PluginLanguage language;
    private volatile Settings settings;

    public Permission getPermissions() {
        if (!getServer().getPluginManager().isPluginEnabled("Vault")) return null;
        return currentVaultProvider(Permission.class);
    }

    public Economy getEconomy() {
        if (!getServer().getPluginManager().isPluginEnabled("Vault")) return null;
        return currentVaultProvider(Economy.class);
    }

    private <T> T currentVaultProvider(Class<T> service) {
        // Vault's own startup can precede registration by the economy or permissions plugin.
        for (RegisteredServiceProvider<T> registration : getServer().getServicesManager().getRegistrations(service)) {
            if (registration.getPlugin().isEnabled()) return registration.getProvider();
        }
        return null;
    }

    public IFactionsHook getFactions() {
        return factions;
    }

    public Settings getSettings() {
        return settings;
    }

    public PluginLanguage getLanguage() {
        return language;
    }

    @Override
    public FileConfiguration getConfig() {
        return activeConfiguration != null ? activeConfiguration : super.getConfig();
    }

    public Map<UUID, User> getUsers() {
        return users;
    }

    public User getOrCreateUser(UUID playerId) {
        User existing = users.get(playerId);
        if (existing != null) return existing;
        User added = new User();
        existing = users.putIfAbsent(playerId, added);
        return existing == null ? added : existing;
    }

    public WildernessSearchQueue getWildernessSearchQueue() {
        return wildernessSearchQueue;
    }

    public boolean isFactionsAvailableForWilderness() {
        return factions.isAvailable();
    }

    public boolean hasFactionsIntegration() {
        return factions.hasDependency();
    }

    @Override
    public void onEnable() {
        try {
            saveDefaultConfig();
            reloadSettings();
        } catch (IOException | InvalidConfigurationException | IllegalArgumentException failure) {
            getLogger().log(Level.SEVERE, "Could not start MineageBasics. Check config.yml and lang.yml.", failure);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        database = new UserDatabase(getDataFolder().toPath().resolve("userdata.json"), getLogger());
        loadDatabase();
        integratePlaceholders();
        if (!getServer().getPluginManager().isPluginEnabled("Vault")) {
            getLogger().warning("Vault is unavailable. Priced commands and Vault permission groups require it.");
        }

        new AntilooterListener(this);
        new AntiPhaseListener(this);
        new FactionMapListener(this);
        new BookLimitListener(this);
        new BorderFallingEntitiesListener(this);
        new InventoryDupeListener(this);
        new CommandListener(this);
        new CropDupeListener(this);
        new DismountListener(this);
        new DispenserListener(this);
        new EnderpearlListener(this);
        new McMMOMiningListener(this);
        new NetherRoofListener(this);
        getServer().getPluginManager().registerEvents(wildernessSearchQueue, this);
    }

    @Override
    public void onDisable() {
        if (settings != null) {
            settings.stopTasks();
            cancelPendingCommands();
        }
        if (database != null) {
            cleanDatabase();
            database.close(users);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String cmdLabel, String[] args) {
        return CommandType.fromCommand(this, sender, args).execute();
    }

    /**
     * Loads MVdW placeholders API dependency.
     */
    public void integratePlaceholders() {
        // Create and register new placeholders.
        Plugin plugin = Bukkit.getPluginManager().getPlugin("MVdWPlaceholderAPI");
        if (plugin != null && plugin.isEnabled() && plugin instanceof PlaceholderAPI) {
            new EnderpearlCooldownPlaceholder(this);
        }
    }

    public void reloadSettings() throws IOException, InvalidConfigurationException {
        PluginConfiguration nextConfiguration = PluginConfiguration.read(this);
        PluginLanguage nextLanguage = PluginLanguage.read(this, language == null);
        Settings nextSettings = new Settings(this);
        nextSettings.load(nextConfiguration.getYaml());
        FactionsSupport nextFactions = FactionsSupport.load(this, nextSettings.getFactionsVersion());
        nextConfiguration.saveUpgrade(this);

        if (settings != null) {
            cancelPendingCommands();
            settings.stopTasks();
        }
        activeConfiguration = nextConfiguration.getYaml();
        factions = nextFactions;
        language = nextLanguage;
        settings = nextSettings;
        settings.startTasks();
    }

    private void cancelPendingCommands() {
        wildernessSearchQueue.cancelAll();
        for (User user : users.values()) {
            for (CommandModifier modifier : user.getModifiers().values()) {
                if (modifier.getTask() != null) modifier.getTask().cancel(false);
            }
        }
    }

    public void saveDatabase() {
        if (database != null) database.save(users);
    }

    public void loadDatabase() {
        users.clear();
        users.putAll(database.load());
    }

    /**
     * Cleans the plugins' database of any outdated information.
     */
    public void cleanDatabase() {
        Iterator<User> users = this.users.values().iterator();
        User user;
        while (users.hasNext()) {
            user = users.next();
            if (cleanUser(user)) {
                users.remove();
            }
        }
    }

    /**
     * Cleans any outdated information from the user and checks to see if the user should still be stored within the
     * main database.
     *
     * @param user the user to clean and check.
     * @return true if the user should removed from the database.
     */
    private boolean cleanUser(User user) {
        // A wilderness request still holds its command state after the warmup has finished.
        if (user.getWildernessTask() != null) return false;

        Iterator<CommandModifier> modifiers = user.getModifiers().values().iterator();
        CommandModifier modifier;

        while (modifiers.hasNext()) {
            modifier = modifiers.next();
            if (cleanModifier(modifier)) {
                modifiers.remove();
            }
        }

        return calculateRemaining(user.getLooterMessageCooldown()) <= 0 &&
                calculateRemaining(user.getEnderpearlCooldown()) <= 0 &&
                calculateRemaining(user.getEnderpearlDoorCooldown()) <= 0 &&
                !user.isThrowingPearl() &&
                user.getValidLocation() == null &&
                !user.isTeleported() &&
                user.getModifiers().isEmpty();
    }

    /**
     * Checks to see if the command modifier still has any active cooldowns, warmups or tasks.
     *
     * @param modifier the modifier to check for.
     * @return true if the modifier should be removed from the database.
     */
    private boolean cleanModifier(CommandModifier modifier) {
        return calculateRemaining(modifier.getCooldown()) <= 0 &&
                calculateRemaining(modifier.getWarmup()) <= 0 &&
                modifier.getTask() == null;
    }

}
