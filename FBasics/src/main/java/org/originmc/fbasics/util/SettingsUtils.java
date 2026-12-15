/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-15. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.util;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.event.EventPriority;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class SettingsUtils {

    public static boolean readBoolean(ConfigurationSection section, String key, boolean fallback) {
        Object value = section.get(key);
        if (value == null) return fallback;
        if (!(value instanceof Boolean)) throw invalid(section, key, "true or false");
        return (Boolean) value;
    }

    public static int readInteger(ConfigurationSection section, String key, int fallback) {
        Object value = section.get(key);
        if (value == null) return fallback;
        if (!(value instanceof Integer)) throw invalid(section, key, "an integer");
        return (Integer) value;
    }

    public static String readString(ConfigurationSection section, String key, String fallback) {
        Object value = section.get(key);
        if (value == null) return fallback;
        if (!(value instanceof String)) throw invalid(section, key, "text");
        return (String) value;
    }

    public static List<String> readStrings(ConfigurationSection section, String key) {
        Object value = section.get(key);
        List<String> strings = new ArrayList<>();
        if (value == null) return strings;
        if (!(value instanceof List<?>)) throw invalid(section, key, "a list of text values");
        for (Object entry : (List<?>) value) {
            if (!(entry instanceof String)) throw invalid(section, key, "a list of text values");
            strings.add((String) entry);
        }
        return strings;
    }

    public static List<Material> readMaterials(ConfigurationSection section, String key) {
        List<Material> materials = new ArrayList<>();
        for (String name : readStrings(section, key)) {
            Material material = Material.getMaterial(name.trim().toUpperCase(Locale.ROOT));
            if (material == null) throw invalid(section, key, "a list of valid material names. Unknown material: " + name);
            materials.add(material);
        }
        return materials;
    }

    public static IllegalArgumentException invalid(ConfigurationSection section, String key, String expectation) {
        String path = section.getCurrentPath();
        return new IllegalArgumentException((path.isEmpty() ? key : path + "." + key) + " must be " + expectation);
    }

    /**
     * Converts a string into an event priority.
     *
     * @param str the string to convert.
     * @return settings as an event priority.
     */
    public static EventPriority getEventPriority(String str) {
        EventPriority priority;
        try {
            priority = EventPriority.valueOf(str.toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            priority = EventPriority.NORMAL;
        }
        return priority;
    }

    /**
     * Converts a string list into a material list.
     *
     * @param settings the list of materials in string form to load.
     * @return settings as a material list.
     */
    public static List<Material> getMaterialList(List<String> settings) {
        List<Material> materials = new ArrayList<>();
        for (String setting : settings) {
            setting = setting.toUpperCase(Locale.ROOT);
            try {
                materials.add(Material.valueOf(setting));
            } catch (Exception e) {
                Bukkit.getLogger().warning("[FBasics] Invalid material " + setting);
            }
        }
        return materials;
    }

    /**
     * Creates the parent directories and a blank file for this file.
     *
     * @param file the file to initialize.
     * @throws IOException
     */
    public static void initialize(File file) throws IOException {
        file.getParentFile().mkdirs();
        file.createNewFile();
    }

}
