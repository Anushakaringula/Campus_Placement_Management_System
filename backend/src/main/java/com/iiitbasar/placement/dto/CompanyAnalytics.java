package com.iiitbasar.placement.dto;

import java.math.BigDecimal;
import java.util.List;

/** The company's own numbers. Percentages are null if there is nothing to divide by. */
public record CompanyAnalytics(
    TpoAnalytics.Funnel funnel,
    List<JobRow> jobs,
    List<RoundRow> rounds
) {

    public record JobRow(
        long id,
        String title,
        String status,
        /** Published, but the deadline has passed. */
        boolean expired,
        long applications,
        /** Applicants whose present profile still meets the job's own rules. */
        long eligible,
        long shortlisted,
        long selected,
        long offersReleased,
        long offersAccepted,
        BigDecimal selectionRate,
        BigDecimal acceptanceRate,
        /** Rounds that are published or skipped. Cancelled rounds count nowhere. */
        long roundsFinished,
        long rounds,
        /** The name of the round that is open now, or null. */
        String openRound
    ) {
    }

    /** One published round. */
    public record RoundRow(
        long id,
        long jobId,
        String jobTitle,
        int sequenceNumber,
        String name,
        boolean mandatory,
        long candidates,
        long passed,
        long failed,
        long absent,
        /** Passed, out of all candidates with a final result. */
        BigDecimal qualificationRate,
        /** Failed or absent, out of the same candidates. */
        BigDecimal eliminationRate
    ) {
    }
}
