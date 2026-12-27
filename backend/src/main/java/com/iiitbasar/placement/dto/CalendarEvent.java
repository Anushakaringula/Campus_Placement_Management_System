package com.iiitbasar.placement.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.iiitbasar.placement.enums.CalendarEventType;

import java.time.LocalDateTime;
import java.util.List;

/**
 * One entry of a calendar. All times are Indian time. `id` belongs to the record that the entry comes
 * from, so only `type` and `id` together are unique. Fields that a viewer may not see are null.
 */
public record CalendarEvent(
    CalendarEventType type,
    long id,
    String title,
    String jobTitle,
    String companyName,
    String studentName,
    /** Of the record, such as CANCELLED. A result is never part of it. */
    String status,
    /** Midnight for an entry that lasts all day. */
    LocalDateTime startAt,
    /** Null if the record has no end. */
    LocalDateTime endAt,
    boolean allDay,
    String mode,
    String place,
    Long jobId,
    Long applicationId,
    /** Sentences about other entries at the same time. */
    List<String> conflicts,
    /** Whose time this takes, and where. Only to find conflicts. */
    @JsonIgnore Long studentId,
    @JsonIgnore String placeKey
) {

    public CalendarEvent withConflicts(List<String> found) {
        return new CalendarEvent(type, id, title, jobTitle, companyName, studentName, status, startAt, endAt, allDay,
            mode, place, jobId, applicationId, found, studentId, placeKey);
    }
}
