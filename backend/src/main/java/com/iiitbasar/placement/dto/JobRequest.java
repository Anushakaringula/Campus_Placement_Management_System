package com.iiitbasar.placement.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Used to create and edit drafts, so only the title is required here.
 * JobService checks what publishing needs. There is deliberately no status
 * or company field: the server decides both.
 */
public record JobRequest(

    @NotBlank(message = "Job title is required")
    @Size(max = 150, message = "Job title must be 150 characters or fewer")
    String title,

    @Size(max = 10000, message = "Description must be 10,000 characters or fewer")
    String description,

    @Size(max = 150, message = "Location must be 150 characters or fewer")
    String location,

    @DecimalMin(value = "0.00", message = "Minimum CGPA must be between 0 and 10")
    @DecimalMax(value = "10.00", message = "Minimum CGPA must be between 0 and 10")
    @Digits(integer = 2, fraction = 2, message = "Minimum CGPA can have up to 2 decimals")
    BigDecimal minimumCgpa,

    @Min(value = 2000, message = "Graduation year must be between 2000 and 2100")
    @Max(value = 2100, message = "Graduation year must be between 2000 and 2100")
    Integer graduationYear,

    @DecimalMin(value = "0.00", message = "Salary cannot be negative")
    @Digits(integer = 8, fraction = 2, message = "Salary must be below 10 crore with up to 2 decimals")
    BigDecimal salary,

    LocalDate applicationDeadline,

    /** Null for a standalone job. JobService checks that the drive is the company's own. */
    Long driveId

) {
}
