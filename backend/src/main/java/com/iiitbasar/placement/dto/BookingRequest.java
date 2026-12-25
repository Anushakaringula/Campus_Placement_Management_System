package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.enums.DriveMode;
import jakarta.validation.constraints.*;

import java.time.LocalDate;

/** Sent by a company. The company comes from the token, and the venue is chosen by the TPO. */
public record BookingRequest(

    @NotNull(message = "Slot is required")
    Long slotId,

    @NotBlank(message = "Drive title is required")
    @Size(max = 150, message = "Drive title must be 150 characters or fewer")
    String driveTitle,

    @NotNull(message = "Drive mode is required")
    DriveMode mode,

    @NotNull(message = "Expected participants is required")
    @Min(value = 1, message = "Expected participants must be 1 to 100000")
    @Max(value = 100000, message = "Expected participants must be 1 to 100000")
    Integer expectedParticipants,

    @NotNull(message = "Registration deadline is required")
    LocalDate registrationDeadline,

    @NotBlank(message = "Describe the recruitment rounds")
    @Size(max = 2000, message = "Recruitment rounds must be 2000 characters or fewer")
    String recruitmentRounds,

    @Size(max = 2000, message = "Infrastructure requirements must be 2000 characters or fewer")
    String infrastructureRequirements,

    @Size(max = 2000, message = "Additional notes must be 2000 characters or fewer")
    String additionalNotes

) {
}
