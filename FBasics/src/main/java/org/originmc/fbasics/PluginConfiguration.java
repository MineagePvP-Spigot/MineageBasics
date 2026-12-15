/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-15. See LICENSE and NOTICE.md. */
package org.originmc.fbasics;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.originmc.fbasics.util.AtomicFiles;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.SequenceNode;
import org.yaml.snakeyaml.nodes.Tag;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

final class PluginConfiguration {

    static final String MODIFIERS = "commands-modifiers";
    static final String SAFE_PROMOTE = "safepromote";
    static final String SAFE_PROMOTE_SHORT = "safepromote-short";
    private static final String ORIGINAL_PROMOTION_REGEX =
            "/(?!s($| ))(|mineagebasics:)(|mineage(b|(|action)basics) )s(|p|afepromote)(| .*)";
    private static final String ORIGINAL_PROMOTION_ALIAS = "/mineagebasics safepromote %2+";

    private final Path path;
    private final byte[] original;
    private final YamlConfiguration yaml;
    private final byte[] upgradedText;

    private PluginConfiguration(Path path, byte[] original, YamlConfiguration yaml, byte[] upgradedText) {
        this.path = path;
        this.original = original;
        this.yaml = yaml;
        this.upgradedText = upgradedText;
    }

    static PluginConfiguration read(FBasics plugin) throws IOException, InvalidConfigurationException {
        Path path = plugin.getDataFolder().toPath().resolve("config.yml");
        byte[] original = Files.readAllBytes(path);
        YamlConfiguration yaml = readYaml(original, "config.yml");
        if (yaml.getKeys(false).isEmpty()) throw new InvalidConfigurationException("config.yml is empty");
        if (yaml.contains("config-version") && (!yaml.isInt("config-version") || yaml.getInt("config-version") < 0)) {
            throw new InvalidConfigurationException("config-version must be a non-negative integer");
        }
        if (yaml.contains("update-config") && !yaml.isBoolean("update-config")) {
            throw new InvalidConfigurationException("update-config must be true or false");
        }

        YamlConfiguration defaults = readBundledYaml(plugin, "config.yml");

        int version = yaml.getInt("config-version", 0);
        int latest = defaults.getInt("config-version");
        boolean upgrade = version < latest && yaml.getBoolean("update-config", true);
        byte[] upgradedText = null;
        if (upgrade) {
            Set<String> existingKeys = new HashSet<>(yaml.getKeys(false));
            copyMissingTopLevel(yaml, defaults);
            boolean migratedPromotion = version < 5 && migrateStockPromotionAlias(yaml, defaults);
            yaml.set("config-version", latest);
            upgradedText = ConfigUpgradeText.build(original, yaml, existingKeys, migratedPromotion);
            if (upgradedText == null) {
                plugin.getLogger().warning("Applied the config upgrade in memory to preserve the layout of config.yml.");
            }
        } else if (version < latest) {
            plugin.getLogger().warning("config.yml is outdated. Missing settings will use the bundled defaults.");
        }
        yaml.setDefaults(defaults);
        return new PluginConfiguration(path, original, yaml, upgradedText);
    }

    YamlConfiguration getYaml() {
        return yaml;
    }

    void saveUpgrade(FBasics plugin) throws IOException {
        if (upgradedText == null) return;
        if (!Arrays.equals(original, Files.readAllBytes(path))) {
            throw new IOException("config.yml changed while it was being loaded. Try reloading again.");
        }
        Path backup = Files.createTempFile(path.getParent(), "config-", ".yml.backup");
        Files.write(backup, original);
        AtomicFiles.replace(path, upgradedText);
        plugin.getLogger().info("Updated config.yml and saved the original to " + backup.getFileName() + ".");
    }

    static YamlConfiguration readBundledYaml(FBasics plugin, String fileName)
            throws IOException, InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        try (InputStream resource = plugin.getResource(fileName)) {
            if (resource == null) throw new IOException("The bundled " + fileName + " is missing");
            yaml.load(new InputStreamReader(resource, StandardCharsets.UTF_8));
        }
        return yaml;
    }

    static YamlConfiguration readYaml(byte[] bytes, String fileName)
            throws IOException, InvalidConfigurationException {
        String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        validateMappingKeys(text, fileName);
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        return yaml;
    }

    private static void validateMappingKeys(String yaml, String fileName) throws InvalidConfigurationException {
        try {
            Node root = new Yaml().compose(new StringReader(yaml));
            Set<Node> visited = Collections.newSetFromMap(new IdentityHashMap<Node, Boolean>());
            Set<Node> active = Collections.newSetFromMap(new IdentityHashMap<Node, Boolean>());
            if (root == null) throw new InvalidConfigurationException(fileName + " is empty");
            validateNode(root, "", fileName, visited, active);
        } catch (YAMLException failure) {
            throw new InvalidConfigurationException(failure);
        }
    }

    private static void validateNode(Node node, String path, String fileName, Set<Node> visited, Set<Node> active)
            throws InvalidConfigurationException {
        if (Tag.NULL.equals(node.getTag())) {
            String description = path.isEmpty() ? fileName : path;
            throw new InvalidConfigurationException(description + " must have a value at line "
                    + (node.getStartMark().getLine() + 1) + ". Use empty quotes for empty text or [] for an empty list.");
        }
        if (active.contains(node)) throw new InvalidConfigurationException("Recursive YAML reference in " + fileName);
        if (!visited.add(node)) return;
        active.add(node);
        if (node instanceof MappingNode) {
            Set<String> keys = new HashSet<>();
            Set<String> impliedSections = new HashSet<>();
            for (NodeTuple entry : ((MappingNode) node).getValue()) {
                Node keyNode = entry.getKeyNode();
                if (!(keyNode instanceof ScalarNode)) {
                    throw new InvalidConfigurationException("Configuration keys must be text at line "
                            + (keyNode.getStartMark().getLine() + 1));
                }
                String key = ((ScalarNode) keyNode).getValue();
                if (key.isEmpty() || Tag.NULL.equals(keyNode.getTag())) {
                    throw new InvalidConfigurationException("Configuration keys must have a name at line "
                            + (keyNode.getStartMark().getLine() + 1));
                }
                if (!keys.add(key)) {
                    throw new InvalidConfigurationException("Duplicate configuration key '" + key + "' at line "
                            + (keyNode.getStartMark().getLine() + 1));
                }
                // Bukkit treats dots as path separators. A nested section and a dotted sibling
                // with the same prefix can overwrite each other depending on declaration order.
                if (impliedSections.contains(key)) throw overlappingKey(key, keyNode, fileName);
                for (int dot = key.indexOf('.'); dot >= 0; dot = key.indexOf('.', dot + 1)) {
                    String parent = key.substring(0, dot);
                    if (keys.contains(parent)) throw overlappingKey(key, keyNode, fileName);
                    impliedSections.add(parent);
                }
                validateNode(entry.getValueNode(), path.isEmpty() ? key : path + "." + key, fileName, visited, active);
            }
        } else if (node instanceof SequenceNode) {
            int index = 0;
            for (Node entry : ((SequenceNode) node).getValue()) {
                validateNode(entry, path + "[" + index++ + "]", fileName, visited, active);
            }
        }
        active.remove(node);
    }

    private static InvalidConfigurationException overlappingKey(String key, Node node, String fileName) {
        return new InvalidConfigurationException("Overlapping configuration key '" + key + "' in " + fileName
                + " at line " + (node.getStartMark().getLine() + 1) + ". Use one section for this path.");
    }

    private static boolean migrateStockPromotionAlias(ConfigurationSection yaml, ConfigurationSection defaults) {
        ConfigurationSection modifiers = yaml.getConfigurationSection(MODIFIERS);
        if (modifiers == null || modifiers.contains(SAFE_PROMOTE_SHORT)) return false;
        ConfigurationSection old = modifiers.getConfigurationSection(SAFE_PROMOTE);
        if (old == null || old.getKeys(false).size() != 2
                || !ORIGINAL_PROMOTION_REGEX.equals(old.get("regex"))
                || !ORIGINAL_PROMOTION_ALIAS.equals(old.get("alias"))) return false;

        Map<String, Object> original = modifiers.getValues(false);
        ConfigurationSection replacement = yaml.createSection(MODIFIERS);
        ConfigurationSection stock = defaults.getConfigurationSection(MODIFIERS);
        for (Map.Entry<String, Object> entry : original.entrySet()) {
            String key = entry.getKey();
            if (SAFE_PROMOTE.equals(key)) {
                copyValue(replacement, SAFE_PROMOTE, stock.getConfigurationSection(SAFE_PROMOTE));
                copyValue(replacement, SAFE_PROMOTE_SHORT, stock.getConfigurationSection(SAFE_PROMOTE_SHORT));
            } else {
                copyValue(replacement, key, entry.getValue());
            }
        }
        return true;
    }

    // Existing sections are user-owned, including an explicitly empty command modifiers section.
    private static void copyMissingTopLevel(ConfigurationSection target, ConfigurationSection defaults) {
        for (Map.Entry<String, Object> entry : defaults.getValues(false).entrySet()) {
            String key = entry.getKey();
            if (!target.contains(key)) {
                copyValue(target, key, entry.getValue());
            }
        }
    }

    static void copyValue(ConfigurationSection target, String key, Object value) {
        if (value instanceof ConfigurationSection) {
            copyMissingTopLevel(target.createSection(key), (ConfigurationSection) value);
        } else {
            target.set(key, value);
        }
    }

}
