package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.entity.Application;
import com.iiitbasar.placement.entity.Interview;
import com.iiitbasar.placement.enums.InterviewMode;
import com.iiitbasar.placement.enums.InterviewStatus;

import java.time.LocalDateTime;

/**
 * An interview as seen by the company that runs it. This is the only response
 * with feedback. `started` is true once the scheduled time has been reached.
 */
public record CompanyInterviewResponse(
    Long id,
    Long applicationId,
    String studentName,
    String rollNumber,
    String jobTitle,
    String roundName,
    LocalDateTime scheduledAt,
    int durationMinutes,
    InterviewMode mode,
    String venue,
    String meetingLink,
    InterviewStatus status,
    String feedback,
    boolean started
) {

    public static CompanyInterviewResponse of(Interview interview, LocalDateTime now) {

        Application application = interview.getApplication();

        return new CompanyInterviewResponse(
            interview.getId(),
            application.getId(),
            application.getStudent().getUser().getName(),
            application.getStudent().getRollNumber(),
            application.getJob().getTitle(),
            interview.getRoundName(),
            interview.getScheduledAt(),
            interview.getDurationMinutes(),
            interview.getMode(),
            interview.getVenue(),
            interview.getMeetingLink(),
            interview.getStatus(),
            interview.getFeedback(),
            !now.isBefore(interview.getScheduledAt())
        );
    }
}
