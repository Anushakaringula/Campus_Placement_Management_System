package com.iiitbasar.placement.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * placedStudents counts people, applications.selected counts selections. A student selected by two
 * companies is one placed student with two selections. With placedFromAcceptance, the placement policy
 * counts a student only after accepting an offer.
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
    OfferCounts offers,
    boolean placedFromAcceptance,
    long placedStudents,
    BigDecimal placementPercentage
) {
}
