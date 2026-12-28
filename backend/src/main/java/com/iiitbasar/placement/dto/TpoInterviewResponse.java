package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.entity.Application;
import com.iiitbasar.placement.entity.Interview;
import com.iiitbasar.placement.enums.InterviewMode;
import com.iiitbasar.placement.enums.InterviewStatus;

import java.time.LocalDateTime;

/** An interview as monitored by the TPO, without the meeting link or the company's feedback. */
public record TpoInterviewResponse(
    Long id,
    Long applicationId,
    String studentName,
    String rollNumber,
    String companyName,
    String jobTitle,
    String roundName,
    LocalDateTime scheduledAt,
    int durationMinutes,
    InterviewMode mode,
    InterviewStatus status
) {

    public static TpoInterviewResponse of(Interview interview) {

        Application application = interview.getApplication();

        return new TpoInterviewResponse(
            interview.getId(),
            application.getId(),
            application.getStudent().getUser().getName(),
            application.getStudent().getRollNumber(),
            application.getJob().getCompany().getCompanyName(),
            application.getJob().getTitle(),
            interview.getRoundName(),
            interview.getScheduledAt(),
            interview.getDurationMinutes(),
            interview.getMode(),
            interview.getStatus()
        );
    }
}
