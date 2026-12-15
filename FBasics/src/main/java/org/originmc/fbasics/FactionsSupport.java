/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginDescriptionFile;
import org.originmc.fbasics.factions.api.FactionsHook;
import org.originmc.fbasics.factions.api.FactionsMode;
import org.originmc.fbasics.factions.api.FactionsVersion;
import org.originmc.fbasics.factions.api.IFactionsHook;

import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class FactionsSupport implements IFactionsHook {

    private static final Pattern VERSION = Pattern.compile("^v?(\\d+)\\.(\\d+)(?:[.\\-+ ].*)?$", Pattern.CASE_INSENSITIVE);
    private final Logger logger;
    private final Plugin dependency;
    private final boolean missingAutoDependency;
    private IFactionsHook hook;

    private FactionsSupport(Logger logger, Plugin dependency, IFactionsHook hook) {
        this(logger, dependency, hook, false);
    }

    private FactionsSupport(Logger logger, Plugin dependency, IFactionsHook hook, boolean missingAutoDependency) {
        this.logger = logger;
        this.dependency = dependency;
        this.hook = hook;
        this.missingAutoDependency = missingAutoDependency;
    }

    static FactionsSupport load(FBasics plugin, FactionsVersion configured) {
        Logger logger = plugin.getLogger();
        Plugin dependency = plugin.getServer().getPluginManager().getPlugin("Factions");
        if (dependency == null) {
            dependency = plugin.getServer().getPluginManager().getPlugin("MineageFactions");
        }
        if (configured == FactionsVersion.NONE) {
            logger.info("Not using any Factions support.");
            return new FactionsSupport(logger, null, new FactionsHook());
        }
        if (configured == FactionsVersion.AUTO && dependency == null) {
            logger.info("Factions is not registered. Features with configured territory restrictions will deny access.");
            return new FactionsSupport(logger, null, new FactionsHook(), true);
        }
        if (dependency == null || !dependency.isEnabled()) {
            logger.warning("Factions is unavailable. Faction territory checks will deny access until it is enabled and MineageBasics is reloaded.");
            return new FactionsSupport(logger, dependency, null);
        }

        PluginDescriptionFile description = dependency.getDescription();
        String installedVersion = description.getVersion();
        FactionsVersion selected = select(configured, description);
        if (selected == null) {
            logger.warning("Unsupported Factions version " + installedVersion + ". Faction territory checks will deny access.");
            return new FactionsSupport(logger, dependency, null);
        }
        try {
            String className = "org.originmc.fbasics.factions." + selected.getAdapter() + ".FactionsHook";
            IFactionsHook hook = Class.forName(className).asSubclass(IFactionsHook.class).newInstance();
            logger.info("Using Factions adapter " + selected.getAdapter() + " for " + dependency.getName() + " " + installedVersion + ".");
            return new FactionsSupport(logger, dependency, hook);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            logger.log(Level.WARNING, "Could not load the Factions adapter. Faction territory checks will deny access.", failure);
            return new FactionsSupport(logger, dependency, null);
        }
    }

    static FactionsVersion select(FactionsVersion configured, PluginDescriptionFile plugin) {
        if (configured != FactionsVersion.AUTO) return configured;
        if ("MineageFactions".equalsIgnoreCase(plugin.getName()) || plugin.getAuthors().contains("Mineage")) {
            return FactionsVersion.MINEAGE;
        }
        // The DebuffPvP Saber-Factions build retains the FactionsUUID 1.6 API under a new version.
        if ("1.0.0".equals(plugin.getVersion()) && "Factions".equals(plugin.getName())
                && "com.massivecraft.factions.FactionsPlugin".equals(plugin.getMain())
                && plugin.getAuthors().contains("DebuffPvP")) {
            return FactionsVersion.V1_6;
        }
        Matcher version = VERSION.matcher(plugin.getVersion().trim());
        if (!version.matches()) return null;
        String major = version.group(1);
        String minor = version.group(2);
        if ("1".equals(major)) {
            if ("6".equals(minor)) return FactionsVersion.V1_6;
            if ("8".equals(minor)) return FactionsVersion.V1_8;
        }
        if ("2".equals(major)) {
            if ("6".equals(minor)) return FactionsVersion.V2_6;
            if ("7".equals(minor) || "8".equals(minor) || "13".equals(minor)) return FactionsVersion.V2_7;
        }
        return null;
    }

    boolean isAvailable() {
        return hook != null && (dependency == null || dependency.isEnabled());
    }

    boolean hasDependency() {
        return dependency != null;
    }

    @Override
    public boolean isWilderness(Location location) {
        if (!isAvailable()) return false;
        try {
            return hook.isWilderness(location);
        } catch (RuntimeException | LinkageError failure) {
            disableHook(failure);
            return false;
        }
    }

    @Override
    public boolean hasAccess(Player player, List<String> factions, FactionsMode mode) {
        return hasAccess(player, player.getLocation(), factions, mode);
    }

    @Override
    public boolean hasAccess(Player player, Location location, List<String> factions, FactionsMode mode) {
        if (mode == FactionsMode.BLACKLIST && factions.isEmpty()) return true;
        if (missingAutoDependency || !isAvailable()) return false;
        try {
            return hook.hasAccess(player, location, factions, mode);
        } catch (RuntimeException | LinkageError failure) {
            disableHook(failure);
            return false;
        }
    }

    private void disableHook(Throwable failure) {
        hook = null;
        logger.log(Level.WARNING, "The Factions adapter failed. Faction territory checks will deny access until reload.", failure);
    }

}
