package com.iiitbasar.placement.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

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

    @DecimalMin(value = "0.00", message = "Minimum 10th percentage must be between 0 and 100")
    @DecimalMax(value = "100.00", message = "Minimum 10th percentage must be between 0 and 100")
    @Digits(integer = 3, fraction = 2, message = "Minimum 10th percentage can have up to 2 decimals")
    BigDecimal minimumTenthPercentage,

    @DecimalMin(value = "0.00", message = "Minimum percentage must be between 0 and 100")
    @DecimalMax(value = "100.00", message = "Minimum percentage must be between 0 and 100")
    @Digits(integer = 3, fraction = 2, message = "Minimum percentage can have up to 2 decimals")
    BigDecimal minimumPreDegreePercentage,

    @Min(value = 0, message = "Maximum active backlogs cannot be negative")
    @Max(value = 100, message = "Maximum active backlogs must be 100 or fewer")
    Integer maximumActiveBacklogs,

    @Min(value = 0, message = "Maximum total backlogs cannot be negative")
    @Max(value = 100, message = "Maximum total backlogs must be 100 or fewer")
    Integer maximumTotalBacklogs,

    // Null or an empty list means that there is no such rule.

    @Size(max = 20, message = "Choose at most 20 graduation years")
    List<@NotNull(message = "Graduation year cannot be empty")
         @Min(value = 2000, message = "Graduation year must be between 2000 and 2100")
         @Max(value = 2100, message = "Graduation year must be between 2000 and 2100") Integer> graduationYears,

    /** Codes from GET /api/branches. */
    @Size(max = 50, message = "Choose at most 50 branches")
    List<@NotBlank(message = "Branch cannot be empty") String> eligibleBranches,

    @Size(max = 30, message = "Add at most 30 skills")
    List<@NotBlank(message = "A skill cannot be empty")
         @Size(max = 50, message = "A skill must be 50 characters or fewer") String> requiredSkills,

    @DecimalMin(value = "0.00", message = "Salary cannot be negative")
    @Digits(integer = 8, fraction = 2, message = "Salary must be below 10 crore with up to 2 decimals")
    BigDecimal salary,

    @Min(value = 1, message = "Vacancies must be between 1 and 10,000")
    @Max(value = 10_000, message = "Vacancies must be between 1 and 10,000")
    Integer vacancies,

    LocalDate applicationDeadline,

    /** Null for a standalone job. JobService checks that the drive is the company's own. */
    Long driveId

) {
}
