package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.enums.ApplicationStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** An application as seen by the hiring company and by the TPO. */
public record ApplicantResponse(
    Long id,
    Long jobId,
    String jobTitle,
    String companyName,
    String studentName,
    String email,
    String rollNumber,
    String branch,
    BigDecimal cgpa,
    Integer graduationYear,
    String resumeUrl,
    LocalDateTime appliedAt,
    ApplicationStatus status
) {
}
