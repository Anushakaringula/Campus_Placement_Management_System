package com.iiitbasar.placement.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

import com.iiitbasar.placement.enums.Degree;
import com.iiitbasar.placement.enums.PreDegreeQualification;

/**
 * The six fields after cgpa are optional. StudentService checks the pairs: a qualification with
 * its percentage, and active with total backlogs. Skills have their own request.
 */
public record StudentRequest(

    @NotBlank(message = "Roll number is required")
    @Size(max = 30)
    String rollNumber,

    /** A code from GET /api/branches. An older profile may also repeat its original text. */
    @NotBlank(message = "Branch is required")
    @Size(max = 50)
    String branch,

    @NotNull(message = "Graduation year is required")
    @Min(2000)
    @Max(2100)
    Integer graduationYear,

    @NotNull(message = "CGPA is required")
    @DecimalMin("0.00")
    @DecimalMax("10.00")
    @Digits(integer = 2, fraction = 2)
    BigDecimal cgpa,

    Degree degree,

    @DecimalMin(value = "0.00", message = "10th percentage must be between 0 and 100")
    @DecimalMax(value = "100.00", message = "10th percentage must be between 0 and 100")
    @Digits(integer = 3, fraction = 2, message = "10th percentage can have up to 2 decimals")
    BigDecimal tenthPercentage,

    PreDegreeQualification preDegreeQualification,

    @DecimalMin(value = "0.00", message = "Percentage must be between 0 and 100")
    @DecimalMax(value = "100.00", message = "Percentage must be between 0 and 100")
    @Digits(integer = 3, fraction = 2, message = "Percentage can have up to 2 decimals")
    BigDecimal preDegreePercentage,

    @Min(value = 0, message = "Active backlogs cannot be negative")
    @Max(value = 100, message = "Active backlogs must be 100 or fewer")
    Integer activeBacklogs,

    @Min(value = 0, message = "Total backlogs cannot be negative")
    @Max(value = 100, message = "Total backlogs must be 100 or fewer")
    Integer totalBacklogs,

    @Pattern(
        regexp = "^[0-9]{10}$",
        message = "Phone number must contain 10 digits"
    )
    String phoneNumber

) {
}