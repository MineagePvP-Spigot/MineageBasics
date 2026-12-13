/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

final class ConfigUpgradeText {

    private final String original;
    private final String newline;
    private final List<Edit> edits = new ArrayList<>();

    private ConfigUpgradeText(String original) {
        this.original = original;
        newline = original.contains("\r\n") ? "\r\n" : "\n";
    }

    static byte[] build(byte[] original, YamlConfiguration upgraded, Set<String> existingKeys,
                        boolean migratedPromotion) throws IOException {
        ConfigUpgradeText plan = new ConfigUpgradeText(new String(original, StandardCharsets.UTF_8));
        Node document = new Yaml().compose(new StringReader(plan.original));
        if (!plan.isBlockMapping(document) || !plan.addRootEdits((MappingNode) document, upgraded, existingKeys)) {
            return null;
        }
        if (migratedPromotion && !plan.addPromotionEdits((MappingNode) document, upgraded)) return null;
        String text = plan.apply();
        if (text == null) return null;
        byte[] candidate = text.getBytes(StandardCharsets.UTF_8);
        try {
            return sameValues(upgraded, PluginConfiguration.readYaml(candidate, "config.yml")) ? candidate : null;
        } catch (InvalidConfigurationException unsupportedLayout) {
            return null;
        }
    }

    private boolean addRootEdits(MappingNode root, YamlConfiguration upgraded, Set<String> existingKeys) {
        if (root.getValue().isEmpty()) return false;
        NodeTuple first = root.getValue().get(0);
        NodeTuple version = entry(root, "config-version");
        YamlConfiguration additions = new YamlConfiguration();
        for (Map.Entry<String, Object> entry : upgraded.getValues(false).entrySet()) {
            if (!existingKeys.contains(entry.getKey())) {
                PluginConfiguration.copyValue(additions, entry.getKey(), entry.getValue());
            }
        }
        int indentation = first.getKeyNode().getStartMark().getColumn();
        if (version == null) {
            int start = first.getKeyNode().getStartMark().getIndex() - indentation;
            if (start < 0 || start > original.length()) return false;
            edits.add(new Edit(start, start, render(additions, indentation)));
            return true;
        }
        String versionToken = scalarToken(version);
        if (versionToken == null || !versionToken.matches("[0-9]+")) return false;
        replaceScalar(version, Integer.toString(upgraded.getInt("config-version")));
        if (!additions.getKeys(false).isEmpty()) {
            insertAfterLine(version.getValueNode().getEndMark().getIndex(), render(additions, indentation));
        }
        return true;
    }

    private boolean addPromotionEdits(MappingNode root, YamlConfiguration upgraded) {
        NodeTuple modifiers = entry(root, PluginConfiguration.MODIFIERS);
        if (modifiers == null || !isBlockMapping(modifiers.getValueNode())) return false;
        NodeTuple promotion = entry((MappingNode) modifiers.getValueNode(), PluginConfiguration.SAFE_PROMOTE);
        if (promotion == null || !isBlockMapping(promotion.getValueNode())) return false;
        MappingNode rule = (MappingNode) promotion.getValueNode();
        NodeTuple regex = entry(rule, "regex");
        NodeTuple alias = entry(rule, "alias");
        String oldRegex = scalarToken(regex);
        if (oldRegex == null || scalarToken(alias) == null) return false;
        if (oldRegex.charAt(0) != '"' && oldRegex.charAt(0) != '\'' && oldRegex.charAt(0) != '/') return false;

        ConfigurationSection newModifiers = upgraded.getConfigurationSection(PluginConfiguration.MODIFIERS);
        String newRegex = newModifiers.getString(PluginConfiguration.SAFE_PROMOTE + ".regex");
        if (oldRegex.charAt(0) == '"') {
            newRegex = "\"" + newRegex.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
        } else if (oldRegex.charAt(0) == '\'') {
            newRegex = "'" + newRegex.replace("'", "''") + "'";
        }
        replaceScalar(regex, newRegex);

        YamlConfiguration addition = new YamlConfiguration();
        String shortAlias = PluginConfiguration.SAFE_PROMOTE_SHORT;
        PluginConfiguration.copyValue(addition, shortAlias, newModifiers.getConfigurationSection(shortAlias));
        int end = Math.max(regex.getValueNode().getEndMark().getIndex(), alias.getValueNode().getEndMark().getIndex());
        insertAfterLine(end, render(addition, promotion.getKeyNode().getStartMark().getColumn()));
        return true;
    }

    private static NodeTuple entry(MappingNode mapping, String key) {
        for (NodeTuple tuple : mapping.getValue()) {
            if (tuple.getKeyNode() instanceof ScalarNode && key.equals(((ScalarNode) tuple.getKeyNode()).getValue())) {
                return tuple;
            }
        }
        return null;
    }

    private boolean isBlockMapping(Node node) {
        if (!(node instanceof MappingNode)) return false;
        int start = node.getStartMark().getIndex();
        if (start < 0 || start >= original.length()) return false;
        char first = original.charAt(start);
        return first != '{' && first != '&' && first != '*' && first != '!';
    }

    private String scalarToken(NodeTuple entry) {
        if (entry == null || !(entry.getValueNode() instanceof ScalarNode)) return null;
        Node value = entry.getValueNode();
        int start = value.getStartMark().getIndex();
        int end = value.getEndMark().getIndex();
        if (start < entry.getKeyNode().getEndMark().getIndex() || end <= start || end > original.length()
                || value.getStartMark().getLine() != value.getEndMark().getLine()) return null;
        return original.substring(start, end);
    }

    private void replaceScalar(NodeTuple entry, String replacement) {
        Node value = entry.getValueNode();
        edits.add(new Edit(value.getStartMark().getIndex(), value.getEndMark().getIndex(), replacement));
    }

    private String render(YamlConfiguration snippet, int indentation) {
        StringBuilder result = new StringBuilder();
        char[] padding = new char[indentation];
        Arrays.fill(padding, ' ');
        for (String line : snippet.saveToString().split("\\r?\\n")) {
            result.append(padding).append(line).append(newline);
        }
        return result.toString();
    }

    private void insertAfterLine(int after, String snippet) {
        int nextLine = original.indexOf('\n', after);
        if (nextLine < 0) {
            edits.add(new Edit(original.length(), original.length(),
                    newline + snippet.substring(0, snippet.length() - newline.length())));
        } else {
            edits.add(new Edit(nextLine + 1, nextLine + 1, snippet));
        }
    }

    private String apply() {
        StringBuilder result = new StringBuilder(original);
        edits.sort(Comparator.comparingInt((Edit edit) -> edit.start).reversed());
        int nextStart = original.length();
        for (Edit edit : edits) {
            if (edit.start < 0 || edit.end < edit.start || edit.end > nextStart) return null;
            result.replace(edit.start, edit.end, edit.text);
            nextStart = edit.start;
        }
        return result.toString();
    }

    private static boolean sameValues(ConfigurationSection expected, ConfigurationSection actual) {
        Map<String, Object> expectedValues = expected.getValues(false);
        Map<String, Object> actualValues = actual.getValues(false);
        if (!expectedValues.keySet().equals(actualValues.keySet())) return false;
        for (Map.Entry<String, Object> entry : expectedValues.entrySet()) {
            Object left = entry.getValue();
            Object right = actualValues.get(entry.getKey());
            if (left instanceof ConfigurationSection && right instanceof ConfigurationSection) {
                if (!sameValues((ConfigurationSection) left, (ConfigurationSection) right)) return false;
            } else if (!Objects.equals(left, right)) {
                return false;
            }
        }
        return true;
    }

    private static final class Edit {
        final int start;
        final int end;
        final String text;

        Edit(int start, int end, String text) {
            this.start = start;
            this.end = end;
            this.text = text;
        }
    }
}
