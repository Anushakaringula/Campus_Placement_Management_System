package com.iiitbasar.placement.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** The TPO assigns the venue and confirms the deadline, which may have passed since the request. */
public record ApproveBookingRequest(

    @NotNull(message = "Registration deadline is required")
    LocalDate registrationDeadline,

    @Size(max = 255, message = "Venue must be 255 characters or fewer")
    String venue

) {
}
