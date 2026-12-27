package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.entity.RecruitmentRound;
import com.iiitbasar.placement.enums.InterviewMode;
import com.iiitbasar.placement.enums.RoundType;
import com.iiitbasar.placement.enums.StudentRoundState;

import java.time.LocalDateTime;

/**
 * A round as seen by a student who applied. It has no feedback, attendance or saved result.
 * The meeting link is sent only to a student who is invited to the round.
 */
public record StudentRoundResponse(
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
    String cancelReason,
    boolean replacement,
    StudentRoundState state
) {

    public static StudentRoundResponse of(RecruitmentRound round, StudentRoundState state) {

        boolean invited = state == StudentRoundState.SCHEDULED || state == StudentRoundState.AWAITING_RESULT;

        return new StudentRoundResponse(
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
            invited ? round.getMeetingLink() : null,
            round.getCancelReason(),
            round.getReplaces() != null,
            state
        );
    }
}
