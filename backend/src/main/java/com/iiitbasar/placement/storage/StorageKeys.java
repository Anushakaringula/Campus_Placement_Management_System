package com.iiitbasar.placement.storage;

import java.util.regex.Pattern;

/** Every storage checks a key before it becomes part of a path or an address. */
final class StorageKeys {

    /** Such as resumes/0f8fad5b-d9cb-469f-a165-70867728950e.pdf. No dots or slashes anywhere else. */
    private static final Pattern KEY = Pattern.compile("[a-z]+/[0-9a-f-]{36}\\.[a-z]{1,5}");

    private StorageKeys() {
    }

    static String check(String key) {
        if (!KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("Invalid storage key");
        }
        return key;
    }
}
