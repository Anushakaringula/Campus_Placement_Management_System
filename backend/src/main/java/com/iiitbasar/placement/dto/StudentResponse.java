package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.enums.Degree;
import com.iiitbasar.placement.enums.PreDegreeQualification;
import com.iiitbasar.placement.enums.VerificationStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * `branch` is a standard code, or the original text of an older profile. `branchName` is null for the latter.
 * `skills` are declared by the student and never verified.
 */
public record StudentResponse(

    Long id,
    Long userId,
    String name,
    String email,
    String rollNumber,
    String branch,
    String branchName,
    Integer graduationYear,
    BigDecimal cgpa,
    Degree degree,
    BigDecimal tenthPercentage,
    PreDegreeQualification preDegreeQualification,
    BigDecimal preDegreePercentage,
    Integer activeBacklogs,
    Integer totalBacklogs,
    List<String> skills,
    String phoneNumber,
    VerificationStatus verificationStatus,
    String rejectionReason,
    LocalDateTime reviewedAt,
    String reviewedBy

) {
}