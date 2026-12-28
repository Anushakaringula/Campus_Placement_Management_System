package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.entity.Application;
import com.iiitbasar.placement.entity.Interview;
import com.iiitbasar.placement.enums.InterviewMode;
import com.iiitbasar.placement.enums.InterviewStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * An interview as seen by the student. It has no feedback field, so the
 * company's internal notes cannot be sent by mistake.
 *
 * `upcoming` means scheduled for today or later. The whole day counts, so an
 * interview does not move to the past while the student is joining it.
 */
public record StudentInterviewResponse(
    Long id,
    Long applicationId,
    String companyName,
    String jobTitle,
    String roundName,
    LocalDateTime scheduledAt,
    int durationMinutes,
    InterviewMode mode,
    String venue,
    String meetingLink,
    InterviewStatus status,
    boolean upcoming
) {

    public static StudentInterviewResponse of(Interview interview, LocalDate today) {

        Application application = interview.getApplication();

        return new StudentInterviewResponse(
            interview.getId(),
            application.getId(),
            application.getJob().getCompany().getCompanyName(),
            application.getJob().getTitle(),
            interview.getRoundName(),
            interview.getScheduledAt(),
            interview.getDurationMinutes(),
            interview.getMode(),
            interview.getVenue(),
            interview.getMeetingLink(),
            interview.getStatus(),
            interview.getStatus() == InterviewStatus.SCHEDULED
                && !interview.getScheduledAt().toLocalDate().isBefore(today)
        );
    }
}
