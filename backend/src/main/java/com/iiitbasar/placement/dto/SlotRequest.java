package com.iiitbasar.placement.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.OptBoolean;
import jakarta.validation.constraints.*;

import java.time.LocalDateTime;

/**
 * Times are local time in India without an offset, such as 2027-01-15T09:00. Strict parsing
 * refuses "2027-01-15T09:00Z", which would otherwise be read as 9 am in India instead of 2:30 pm.
 */
public record SlotRequest(

    @NotNull(message = "Start time is required")
    @JsonFormat(lenient = OptBoolean.FALSE)
    LocalDateTime startAt,

    @NotNull(message = "End time is required")
    @JsonFormat(lenient = OptBoolean.FALSE)
    LocalDateTime endAt,

    @Size(max = 500, message = "Notes must be 500 characters or fewer")
    String notes

) {
}
