package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.enums.DriveMode;
import jakarta.validation.constraints.*;

import java.time.LocalDate;

/** A drive the TPO places without a booking request. The date and time come from the slot. */
public record DriveCreateRequest(

    @NotNull(message = "Company is required")
    Long companyId,

    @NotNull(message = "Slot is required")
    Long slotId,

    @Size(max = 150, message = "Title must be 150 characters or fewer")
    String title,

    @NotNull(message = "Registration deadline is required")
    LocalDate registrationDeadline,

    @NotNull(message = "Drive mode is required")
    DriveMode mode,

    @Size(max = 255, message = "Venue must be 255 characters or fewer")
    String venue

) {

    public DriveRequest details() {
        return new DriveRequest(title, registrationDeadline, mode, venue);
    }
}
