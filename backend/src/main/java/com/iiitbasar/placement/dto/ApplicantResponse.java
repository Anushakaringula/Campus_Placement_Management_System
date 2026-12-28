package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.enums.ApplicationStatus;
import com.iiitbasar.placement.enums.Degree;
import com.iiitbasar.placement.enums.OfferStatus;
import com.iiitbasar.placement.enums.PreDegreeQualification;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * An application as seen by the hiring company and by the TPO. `skills` are declared by the student and never verified.
 * `resumeFileName` is set if there is an uploaded resume, and `resumeUrl` if there is a link.
 */
public record ApplicantResponse(
    Long id,
    Long jobId,
    String jobTitle,
    String companyName,
    String studentName,
    String email,
    String rollNumber,
    String branch,
    String branchName,
    BigDecimal cgpa,
    Integer graduationYear,
    Degree degree,
    BigDecimal tenthPercentage,
    PreDegreeQualification preDegreeQualification,
    BigDecimal preDegreePercentage,
    Integer activeBacklogs,
    Integer totalBacklogs,
    List<String> skills,
    String resumeFileName,
    String resumeUrl,
    LocalDateTime appliedAt,
    ApplicationStatus status,
    /** Shortlisted, and passed every mandatory round of the job, if it has any. */
    boolean readyToSelect,
    /** Of the newest offer. Null if there is none. */
    OfferStatus offerStatus,
    /** Why, by whom and when. Null if not rejected, or if it was not recorded at the time. */
    String rejectionReason,
    String rejectedByName,
    LocalDateTime rejectedAt
) {
}
