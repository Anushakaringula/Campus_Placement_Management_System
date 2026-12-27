package com.iiitbasar.placement.dto;

/** One job in the TPO's overview. `currentRound` is null while no round is open. */
public record TpoRecruitmentSummary(
    Long jobId,
    String jobTitle,
    String companyName,
    int rounds,
    int completedRounds,
    String currentRound,
    ApplicationCounts applications
) {
}
