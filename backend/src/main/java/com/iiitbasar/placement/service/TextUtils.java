package com.iiitbasar.placement.service;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;

final class TextUtils {

    private TextUtils() {
    }

    /** Optional text is stored as NULL rather than as an empty string. */
    static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /**
     * For LIKE on lower-case text, with a backslash as the escape character. % and _ have a special meaning in
     * LIKE. Here they must match only themselves.
     */
    /** "1 offer", "2 offers" */
    static String count(long number, String noun) {
        return number + " " + noun + (number == 1 ? "" : "s");
    }

    /** With Indian grouping: 1200000 becomes "₹12,00,000". */
    static String rupees(BigDecimal amount) {

        String[] parts = amount.stripTrailingZeros().toPlainString().split("\\.");

        return "₹" + parts[0].replaceAll("(\\d)(?=(\\d\\d)+\\d$)", "$1,")
            + (parts.length == 1 ? "" : "." + (parts[1] + "0").substring(0, 2));
    }

    static String containsPattern(String search) {

        String text = search.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");

        return "%" + text + "%";
    }

    /** Two skills with the same key are the same skill: " Spring  boot" and "Spring Boot". */
    static String skillKey(String skill) {
        return tidy(skill).toLowerCase(Locale.ROOT);
    }

    /** Removes extra spaces and duplicates, and sorts. The first spelling of a duplicate is kept. */
    static List<String> tidySkills(Collection<String> skills) {

        TreeMap<String, String> byKey = new TreeMap<>();

        for (String skill : skills) {
            byKey.putIfAbsent(skillKey(skill), tidy(skill));
        }

        return List.copyOf(byKey.values());
    }

    /** "  HR   Round " becomes "HR Round". */
    static String tidy(String skill) {
        return skill.trim().replaceAll("\\s+", " ");
    }
}
