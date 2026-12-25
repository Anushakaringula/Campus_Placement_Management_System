package com.iiitbasar.placement.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/** The deadline is sent too, because the old one may be after the new date. */
public record RescheduleDriveRequest(

    @NotNull(message = "Slot is required")
    Long slotId,

    @NotNull(message = "Registration deadline is required")
    LocalDate registrationDeadline

) {
}
