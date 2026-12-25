package com.iiitbasar.placement.service;

final class TextUtils {

    private TextUtils() {
    }

    /** Optional text is stored as NULL rather than as an empty string. */
    static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
