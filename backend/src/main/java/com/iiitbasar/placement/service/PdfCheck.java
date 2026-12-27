package com.iiitbasar.placement.service;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Looks at the content of an upload, because the file name and type sent by a browser prove nothing.
 *
 * This is a basic check and not a virus scanner. It reads the visible structure of the file. Content
 * inside compressed parts of a PDF is not examined, so a determined attacker can hide a script there.
 */
final class PdfCheck {

    private static final Pattern START = Pattern.compile("%PDF-[12]\\.\\d");
    private static final int END_LENGTH = 1024;

    private static final Pattern ENCRYPTED = Pattern.compile("/Encrypt\\s*(\\d+\\s+\\d+\\s+R|<<)");

    /** Scripts, starting programs, and other files inside the PDF. A resume needs none of them. */
    private static final Pattern ACTIVE = Pattern.compile("/S\\s*/(JavaScript|Launch)\\b|/EmbeddedFiles\\b");

    private PdfCheck() {
    }

    /** What is wrong with the file, in words for the student. Empty if it can be accepted. */
    static Optional<String> problem(byte[] content) {

        if (content.length == 0) {
            return Optional.of("This file is empty");
        }

        // One character for each byte, so nothing is lost or changed.
        String text = new String(content, StandardCharsets.ISO_8859_1);
        String end = text.substring(Math.max(0, text.length() - END_LENGTH));

        if (!START.matcher(text).lookingAt()) {
            return Optional.of("This is not a PDF file");
        }
        if (!end.contains("%%EOF")) {
            return Optional.of("This PDF is damaged or incomplete");
        }
        if (ENCRYPTED.matcher(text).find()) {
            return Optional.of("This PDF is protected with a password. Save it without protection");
        }
        if (ACTIVE.matcher(text).find()) {
            return Optional.of("This PDF contains scripts or attached files. Export it again as a plain PDF");
        }

        return Optional.empty();
    }
}
