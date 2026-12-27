package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.enums.ApplicationStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** An application as seen by the student who made it. */
public record StudentApplicationResponse(
    Long id,
    Long jobId,
    String jobTitle,
    String companyName,
    String jobLocation,
    BigDecimal salary,
    LocalDateTime appliedAt,
    ApplicationStatus status,
    SubmittedResume resume,
    String resumeUrl
) {
}
