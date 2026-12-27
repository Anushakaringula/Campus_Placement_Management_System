package com.iiitbasar.placement.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Every percentage is null if there is nothing to divide by, which is not the same as 0%.
 * docs/features/08-analytics-reports.md defines each number.
 */
public record TpoAnalytics(
    /** True if a student counts as placed only after accepting an offer. From the placement policy. */
    boolean placedFromAcceptance,
    /** The graduation years that exist, for the filter. */
    List<Integer> graduationYears,
    Activity activity,
    Funnel funnel,
    StudentGroup students,
    List<StudentGroup> branches,
    List<StudentGroup> batches,
    List<CompanyRow> companies,
    List<Month> months,
    List<DriveRow> drives
) {

    /** Follows only the company filter. */
    public record Activity(
        long companies,
        /** With at least one published job or a drive that was not cancelled. */
        long participatingCompanies,
        long jobs,
        long drives,
        long completedDrives
    ) {
    }

    /** The first five count applications, so each one is a part of the one before. The others count offers. */
    public record Funnel(
        long applications,
        long shortlisted,
        long selected,
        long offered,
        long accepted,
        long offersReleased,
        long offersPending,
        long offersAccepted,
        long offersDeclined,
        long offersExpired,
        long offersRevoked,
        BigDecimal shortlistRate,
        BigDecimal selectionRate,
        /** Accepted offers out of those that were accepted, declined or expired. */
        BigDecimal acceptanceRate
    ) {
    }

    /** All students, one branch or one batch. Each student counts once. */
    public record StudentGroup(
        String label,
        long students,
        long verified,
        long applicants,
        long selected,
        long accepted,
        /** Selected or accepted, whichever the placement policy says. */
        long placed,
        long multipleOffers,
        /** Placed nowhere, and allowed to apply by the placement policy. Ignores the company and date filters. */
        long eligibleUnplaced,
        /** Of all students in the group. */
        BigDecimal placementRate,
        // The best accepted package of each student.
        BigDecimal highest,
        BigDecimal average,
        BigDecimal median
    ) {
    }

    public record CompanyRow(
        long id,
        String companyName,
        long jobs,
        long applications,
        long shortlisted,
        long selected,
        long offersReleased,
        long offersAccepted,
        long studentsAccepted,
        BigDecimal selectionRate,
        BigDecimal acceptanceRate,
        BigDecimal highest,
        BigDecimal average
    ) {
    }

    /** `month` is such as "2027-01". */
    public record Month(
        String month,
        long applications,
        long offersReleased,
        long offersAccepted,
        /** Students who accepted their first offer in this month. */
        long newStudents
    ) {
    }

    public record DriveRow(
        long id,
        String title,
        String companyName,
        LocalDate driveDate,
        String status,
        long jobs,
        long applications,
        long selected,
        long offersAccepted,
        BigDecimal selectionRate
    ) {
    }
}
