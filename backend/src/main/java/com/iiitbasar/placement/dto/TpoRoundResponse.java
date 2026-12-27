package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.entity.RecruitmentRound;
import com.iiitbasar.placement.enums.InterviewMode;
import com.iiitbasar.placement.enums.RoundStatus;
import com.iiitbasar.placement.enums.RoundType;

import java.time.LocalDateTime;

/**
 * A round as monitored by the TPO: numbers only. Attendance is shown as soon as it is recorded.
 * `passed` and `failed` are null until the company publishes the results.
 */
public record TpoRoundResponse(
    Long id,
    int sequenceNumber,
    RoundType type,
    String name,
    boolean mandatory,
    LocalDateTime scheduledAt,
    InterviewMode mode,
    String venue,
    RoundStatus status,
    long candidates,
    long attended,
    long absent,
    long notRecorded,
    Long passed,
    Long failed
) {

    public static TpoRoundResponse of(RecruitmentRound round, RoundCounts counts) {

        boolean published = round.getStatus() == RoundStatus.PUBLISHED;

        return new TpoRoundResponse(
            round.getId(),
            round.getSequenceNumber(),
            round.getType(),
            round.getName(),
            round.isMandatory(),
            round.getScheduledAt(),
            round.getMode(),
            round.getVenue(),
            round.getStatus(),
            counts.candidates(),
            counts.present() + counts.passed() + counts.failed(),
            counts.absent(),
            counts.pending(),
            published ? counts.passed() : null,
            published ? counts.failed() : null
        );
    }
}
