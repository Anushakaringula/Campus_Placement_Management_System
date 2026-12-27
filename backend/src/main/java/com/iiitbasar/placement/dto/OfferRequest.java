package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.enums.EmploymentType;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** The terms of an offer. OfferService checks the dates against the clock and each other. */
public record OfferRequest(

    @NotBlank(message = "Job title is required")
    @Size(max = 150, message = "Job title must be 150 characters or fewer")
    String jobTitle,

    @NotNull(message = "Annual compensation is required")
    @Positive(message = "Annual compensation must be more than 0")
    @Digits(integer = 8, fraction = 2, message = "Annual compensation must be below 10 crore with up to 2 decimals")
    BigDecimal annualCompensation,

    @NotNull(message = "Choose an employment type")
    EmploymentType employmentType,

    @NotBlank(message = "Work location is required")
    @Size(max = 150, message = "Work location must be 150 characters or fewer")
    String workLocation,

    @NotNull(message = "Joining date is required")
    LocalDate joiningDate,

    @NotNull(message = "Acceptance deadline is required")
    LocalDateTime acceptanceDeadline,

    @Size(max = 2000, message = "Instructions must be 2,000 characters or fewer")
    String additionalInstructions

) {
}
