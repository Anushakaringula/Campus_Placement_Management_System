package com.iiitbasar.placement.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * placedStudents counts people, applications.selected counts offers. A student
 * selected by two companies is one placed student with two selected applications.
 */
public record TpoDashboardResponse(
    long totalStudents,
    VerificationCounts verification,
    List<BranchCount> studentsByBranch,
    long totalCompanies,
    DriveCounts drives,
    SlotCounts slots,
    JobCounts jobs,
    ApplicationCounts applications,
    InterviewCounts interviews,
    long placedStudents,
    BigDecimal placementPercentage
) {
}
