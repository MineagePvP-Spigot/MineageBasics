/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics;

import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.originmc.fbasics.util.MessageUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class PluginLanguage {

    private static final String FILE_NAME = "lang.yml";
    private final YamlConfiguration messages;
    private final String prefix;

    private PluginLanguage(YamlConfiguration messages) {
        this.messages = messages;
        this.prefix = ChatColor.translateAlternateColorCodes('&', messages.getString("Prefix").trim());
    }

    static PluginLanguage read(FBasics plugin, boolean firstLoad) throws IOException, InvalidConfigurationException {
        YamlConfiguration defaults = PluginConfiguration.readBundledYaml(plugin, FILE_NAME);
        Path path = plugin.getDataFolder().toPath().resolve(FILE_NAME);
        try {
            if (Files.notExists(path)) plugin.saveResource(FILE_NAME, false);
            YamlConfiguration configured = PluginConfiguration.readYaml(Files.readAllBytes(path), FILE_NAME);
            for (String key : defaults.getKeys(true)) {
                Object value = configured.get(key);
                if (value == null) continue;
                boolean section = defaults.isConfigurationSection(key);
                if (section ? !(value instanceof ConfigurationSection) : !(value instanceof String)) {
                    throw new InvalidConfigurationException(key + (section ? " must be a section." : " must be text."));
                }
            }
            configured.setDefaults(defaults);
            return new PluginLanguage(configured);
        } catch (IOException | InvalidConfigurationException failure) {
            String problem = "Could not read " + FILE_NAME + ". " + failure.getMessage();
            if (!firstLoad) throw new InvalidConfigurationException(problem, failure);
            plugin.getLogger().warning(problem + " Using bundled messages.");
            return new PluginLanguage(defaults);
        }
    }

    public String text(String key, String... replacements) {
        String message = messages.getString(key);
        for (int index = 0; index < replacements.length; index += 2) {
            message = message.replace(replacements[index], replacements[index + 1]);
        }
        return message.trim();
    }

    public void send(CommandSender sender, String key, String... replacements) {
        String message = ChatColor.translateAlternateColorCodes('&', text(key, replacements));
        if (message.isEmpty()) return;
        if (!prefix.isEmpty() && !message.equals(prefix)) {
            // The editable template allowed reload.success to include its own prefix.
            if (message.startsWith(prefix) && message.length() > prefix.length()
                    && Character.isWhitespace(message.charAt(prefix.length()))) {
                message = message.substring(prefix.length()).trim();
            }
            message = prefix + " " + ChatColor.RESET + message;
        }
        MessageUtils.sendMessage(sender, message);
    }

    public void sendUnprefixed(CommandSender sender, String key, String... replacements) {
        MessageUtils.sendMessage(sender, text(key, replacements));
    }
}
