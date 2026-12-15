/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-15. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.util;

import org.apache.commons.lang.StringUtils;

import java.util.ArrayList;
import java.util.List;

public final class DurationUtils {

    /**
     * Get a worded duration from milliseconds.
     *
     * @param millis amount of milliseconds.
     * @return worded duration format.
     */
    public static String format(long millis) {
        // Round active cooldowns up so a player is never told to wait 0 seconds.
        long total = millis <= 0 ? 0 : 1 + (millis - 1) / 1000;
        long days = total / 86400;
        long hours = total / 3600 % 24;
        long minutes = total / 60 % 60;
        long seconds = total % 60;
        List<String> parts = new ArrayList<>(4);
        if (days > 0) parts.add(days + (days != 1 ? " days" : " day"));
        if (hours > 0) parts.add(hours + (hours != 1 ? " hours" : " hour"));
        if (minutes > 0) parts.add(minutes + (minutes != 1 ? " minutes" : " minute"));
        if (parts.isEmpty() || seconds != 0) {
            parts.add(seconds + (seconds != 1 ? " seconds" : " second"));
        }

        String formatted = StringUtils.join(parts, ", ");
        if (formatted.contains(", ")) {
            int index = formatted.lastIndexOf(", ");
            StringBuilder builder = new StringBuilder(formatted);
            formatted = builder.replace(index, index + 2, " and ").toString();
        }

        return formatted;
    }

    /**
     * Used for calculating the time remaining of a cooldown.
     *
     * @param end when the cooldown ends.
     * @return the time remaining in milliseconds.
     */
    public static long calculateRemaining(long end) {
        return end - System.currentTimeMillis();
    }

}
