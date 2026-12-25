package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.enums.VerificationStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record StudentResponse(

    Long id,
    Long userId,
    String name,
    String email,
    String rollNumber,
    String branch,
    Integer graduationYear,
    BigDecimal cgpa,
    String phoneNumber,
    VerificationStatus verificationStatus,
    String rejectionReason,
    LocalDateTime reviewedAt,
    String reviewedBy

) {
}