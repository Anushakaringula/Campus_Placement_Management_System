package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.enums.JobStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Job as seen by its company and by the TPO. `drive` is null for a standalone job. */
public record JobResponse(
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
    /** Null for a draft or an old job. No offer can be released without it. */
    Integer vacancies,
    /** Offers that are waiting or accepted. */
    long placesUsed,
    LocalDate applicationDeadline,
    JobStatus status,
    boolean expired,
    LocalDateTime createdAt,
    DriveResponse drive
) {
}
