package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.enums.DriveMode;
import jakarta.validation.constraints.*;

import java.time.LocalDate;

/**
 * Drive details that the TPO may edit. There is deliberately no company, status, date or time:
 * the company never changes, status has its own endpoints, and only rescheduling to an available
 * slot changes the time. PlacementDriveService checks the rules that depend on the date or mode.
 */
public record DriveRequest(

    @Size(max = 150, message = "Title must be 150 characters or fewer")
    String title,

    @NotNull(message = "Registration deadline is required")
    LocalDate registrationDeadline,

    @NotNull(message = "Drive mode is required")
    DriveMode mode,

    @Size(max = 255, message = "Venue must be 255 characters or fewer")
    String venue

) {
}
