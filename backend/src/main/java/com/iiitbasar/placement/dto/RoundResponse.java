package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.entity.RecruitmentRound;
import com.iiitbasar.placement.enums.InterviewMode;
import com.iiitbasar.placement.enums.RoundStatus;
import com.iiitbasar.placement.enums.RoundType;

import java.time.LocalDateTime;

/**
 * A round as seen by the company. `openProblem` says why a planned round cannot be opened now, and
 * is null if it can. Then `eligible` is the number of applicants who would take part.
 * `replacement` is true for a round that repeats a cancelled one.
 */
public record RoundResponse(
    Long id,
    int sequenceNumber,
    RoundType type,
    boolean usesInterviews,
    String name,
    boolean mandatory,
    String instructions,
    LocalDateTime scheduledAt,
    InterviewMode mode,
    String venue,
    String meetingLink,
    RoundStatus status,
    LocalDateTime openedAt,
    LocalDateTime publishedAt,
    String cancelReason,
    boolean replacement,
    RoundCounts counts,
    String openProblem,
    Long eligible
) {

    public static RoundResponse of(
            RecruitmentRound round, RoundCounts counts, String openProblem, Long eligible) {

        return new RoundResponse(
            round.getId(),
            round.getSequenceNumber(),
            round.getType(),
            round.getType().usesInterviews(),
            round.getName(),
            round.isMandatory(),
            round.getInstructions(),
            round.getScheduledAt(),
            round.getMode(),
            round.getVenue(),
            round.getMeetingLink(),
            round.getStatus(),
            round.getOpenedAt(),
            round.getPublishedAt(),
            round.getCancelReason(),
            round.getReplaces() != null,
            counts,
            openProblem,
            eligible
        );
    }
}
