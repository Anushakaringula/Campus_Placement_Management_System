package com.iiitbasar.placement.mail;

/** One finished email. The sender is a setting, so it is not part of it. */
public record Email(String to, String subject, String text, String html) {
}
