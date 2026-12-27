package com.iiitbasar.placement.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * The fields of a record that the audit log may keep, copied at one moment. Every field is named
 * by the caller. An entity or a request can never be passed in whole, so a new column does not
 * end up in the log unless somebody decides that it should.
 */
public final class AuditState {

    private static final int MAX_TEXT = 300;
    private static final Pattern SECRET = Pattern.compile(
        "password|token|secret|jwt", Pattern.CASE_INSENSITIVE
    );

    /** Compared by its real value, but saved only as the word "Hidden". */
    private record Hidden(String value) {
    }

    private final Map<String, Object> fields = new LinkedHashMap<>();

    private AuditState() {
    }

    public static AuditState of(String field, Object value) {
        return new AuditState().with(field, value);
    }

    public AuditState with(String field, Object value) {
        return put(field, simple(field, value));
    }

    /** For private values, such as a meeting link. The log shows that it changed, not what it is. */
    public AuditState withHidden(String field, String value) {
        return put(field, value == null ? null : new Hidden(value));
    }

    private AuditState put(String field, Object value) {

        if (SECRET.matcher(field).find()) {
            throw new IllegalArgumentException(field + " must never be written to the audit log");
        }

        fields.put(field, value);
        return this;
    }

    /** The fields to save: all that have a value, or only those that differ from `other`. */
    Map<String, Object> comparedTo(AuditState other) {

        Map<String, Object> result = new LinkedHashMap<>();

        fields.forEach((field, value) -> {
            boolean keep = other == null
                    ? value != null
                    : !other.fields.containsKey(field)
                        || !Objects.equals(value, other.fields.get(field));
            if (keep) {
                result.put(field, toSave(value));
            }
        });

        return result;
    }

    /** Both must have the same fields. */
    boolean differsFrom(AuditState other) {
        return !comparedTo(other).isEmpty();
    }

    /** Text is shortened only here, after comparing, so a change near the end is still noticed. */
    private static Object toSave(Object value) {

        return switch (value) {
            case Hidden hidden -> "Hidden";
            case String text when text.length() > MAX_TEXT -> text.substring(0, MAX_TEXT) + "…";
            case null, default -> value;
        };
    }

    private static Object simple(String field, Object value) {

        return switch (value) {
            case null -> null;
            case String text -> text;
            case Boolean flag -> flag;
            case Integer number -> number;
            case Long number -> number;
            // 8.5 from a request and 8.50 from the database are the same number.
            case BigDecimal number -> new BigDecimal(number.stripTrailingZeros().toPlainString());
            case Enum<?> constant -> constant.name();
            case LocalDate date -> date.toString();
            case LocalDateTime time -> time.toString();
            case Collection<?> items -> items.stream()
                    .map(item -> String.valueOf(simple(field, item)))
                    .sorted()
                    .toList();
            default -> throw new IllegalArgumentException(
                field + " is a " + value.getClass().getSimpleName()
                    + ". Pass single values to the audit log, not whole objects"
            );
        };
    }
}
