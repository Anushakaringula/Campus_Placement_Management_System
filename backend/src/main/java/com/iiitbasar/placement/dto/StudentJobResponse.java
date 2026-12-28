package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.enums.ApplicationStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Open job as seen by a student, with that student's own eligibility. The application fields are null until they apply, and `drive` is null for a standalone job. */
public record StudentJobResponse(
    Long id,
    String companyName,
    String title,
    String description,
    String location,
    BigDecimal minimumCgpa,
    BigDecimal minimumTenthPercentage,
    BigDecimal minimumPreDegreePercentage,
    Integer maximumActiveBacklogs,
    Integer maximumTotalBacklogs,
    List<Integer> graduationYears,
    List<BranchResponse> eligibleBranches,
    List<String> requiredSkills,
    BigDecimal salary,
    Integer vacancies,
    LocalDate applicationDeadline,
    EligibilityResponse eligibility,
    Long applicationId,
    ApplicationStatus applicationStatus,
    DriveResponse drive
) {
}
