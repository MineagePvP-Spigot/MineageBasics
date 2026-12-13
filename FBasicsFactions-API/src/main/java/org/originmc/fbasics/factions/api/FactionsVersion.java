/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.factions.api;

import java.util.HashMap;
import java.util.Locale;

public enum FactionsVersion {

    AUTO(null, "automatic", "auto"),
    NONE(null, "none"),
    MINEAGE("mineage", "mineage", "mineagefactions", "mineagefactions v1.0.0"),
    V2_7("v2_7", "v2_7", "v2.7", "2.7", "27", "v2.8", "2.8", "v2.13.7", "2.13.7"),
    V2_6("v2_6", "v2_6", "v2.6", "2.6", "26"),
    V1_8("v1_8", "v1_8", "v1.8", "1.8", "18"),
    V1_6("v1_6", "v1_6", "v1.6", "1.6", "16");

    private static final HashMap<String, FactionsVersion> BY_ALIAS = new HashMap<>();

    private final String[] aliases;
    private final String adapter;

    FactionsVersion(String adapter, String... aliases) {
        this.adapter = adapter;
        this.aliases = aliases;
    }

    public String getAdapter() {
        return adapter;
    }

    public static FactionsVersion parse(String str) {
        FactionsVersion version = str == null ? null : BY_ALIAS.get(str.trim().toLowerCase(Locale.ROOT));
        if (version == null) {
            throw new IllegalArgumentException("Invalid factions-version: " + str);
        }
        return version;
    }

    static {
        for (FactionsVersion version : values()) {
            for (String alias : version.aliases) {
                BY_ALIAS.put(alias, version);
            }
        }
    }

}
