package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.entity.Application;
import com.iiitbasar.placement.entity.Interview;
import com.iiitbasar.placement.entity.ResultCorrection;
import com.iiitbasar.placement.entity.RoundResult;
import com.iiitbasar.placement.enums.ApplicationStatus;
import com.iiitbasar.placement.enums.InterviewStatus;
import com.iiitbasar.placement.enums.RoundResultStatus;

import java.time.LocalDateTime;
import java.util.List;

/**
 * A candidate as seen by the company. This is the only response with the feedback of a round.
 * `interviews` stays empty unless the round uses interviews.
 */
public record RoundCandidateResponse(
    Long applicationId,
    String studentName,
    String rollNumber,
    String branch,
    ApplicationStatus applicationStatus,
    RoundResultStatus status,
    String feedback,
    Integer version,
    List<RoundInterview> interviews,
    List<Correction> corrections
) {

    public record RoundInterview(Long id, String name, LocalDateTime scheduledAt, InterviewStatus status) {
    }

    /** Oldest first. */
    public record Correction(
            RoundResultStatus from, RoundResultStatus to, String reason, LocalDateTime correctedAt) {
    }

    public static RoundCandidateResponse of(
            RoundResult result, List<Interview> interviews, List<ResultCorrection> corrections) {

        Application application = result.getApplication();

        return new RoundCandidateResponse(
            application.getId(),
            application.getStudent().getUser().getName(),
            application.getStudent().getRollNumber(),
            application.getStudent().getBranch(),
            application.getStatus(),
            result.getStatus(),
            result.getFeedback(),
            result.getVersion(),
            interviews.stream()
                .map(i -> new RoundInterview(i.getId(), i.getRoundName(), i.getScheduledAt(), i.getStatus()))
                .toList(),
            corrections.stream()
                .map(c -> new Correction(
                    c.getPreviousStatus(), c.getNewStatus(), c.getReason(), c.getCorrectedAt()))
                .toList()
        );
    }
}
