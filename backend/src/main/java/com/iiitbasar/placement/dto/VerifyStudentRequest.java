package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.enums.Degree;
import com.iiitbasar.placement.enums.PreDegreeQualification;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/**
 * The academic details the TPO had on screen when they clicked Verify. They are
 * only compared with the saved profile and never stored, so a student cannot
 * change the CGPA just before approval and have the unseen value approved.
 */
public record VerifyStudentRequest(

    @NotBlank(message = "Roll number is required")
    String rollNumber,

    @NotBlank(message = "Branch is required")
    String branch,

    @NotNull(message = "Graduation year is required")
    Integer graduationYear,

    @NotNull(message = "CGPA is required")
    BigDecimal cgpa,

    // Null when the student has not provided them.
    Degree degree,
    BigDecimal tenthPercentage,
    PreDegreeQualification preDegreeQualification,
    BigDecimal preDegreePercentage,
    Integer activeBacklogs,
    Integer totalBacklogs

) {
}
