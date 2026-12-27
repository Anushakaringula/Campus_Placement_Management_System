package com.iiitbasar.placement.service;

import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Dates and times in messages and emails, written exactly like those on the website (utils/format.js). */
final class DisplayTime {

    private static final Locale INDIA = Locale.forLanguageTag("en-IN");

    /** 15 Jan 2027 */
    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", INDIA);

    /** 9:00 am */
    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", INDIA);

    /** 15 Jan 2027, 9:00 am IST */
    static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a 'IST'", INDIA);

    private DisplayTime() {
    }
}
