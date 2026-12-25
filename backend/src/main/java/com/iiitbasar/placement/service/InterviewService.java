package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.CompanyInterviewResponse;
import com.iiitbasar.placement.dto.InterviewRequest;
import com.iiitbasar.placement.dto.StudentInterviewResponse;
import com.iiitbasar.placement.dto.TpoInterviewResponse;
import com.iiitbasar.placement.entity.Application;
import com.iiitbasar.placement.entity.Interview;
import com.iiitbasar.placement.enums.ApplicationStatus;
import com.iiitbasar.placement.enums.InterviewMode;
import com.iiitbasar.placement.enums.InterviewStatus;
import com.iiitbasar.placement.exception.InvalidFieldsException;
import com.iiitbasar.placement.repository.ApplicationRepository;
import com.iiitbasar.placement.repository.InterviewRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Every change locks the application row first and the interview row second.
 * Application status changes lock the same application row, so scheduling,
 * rescheduling, completing, cancelling, selecting, rejecting and withdrawing
 * all run one after the other for one application.
 *
 * The rule this protects: only a SHORTLISTED application has SCHEDULED interviews.
 */
@Service
public class InterviewService {

    private final InterviewRepository interviewRepository;
    private final ApplicationRepository applicationRepository;
    private final Clock clock;

    public InterviewService(
            InterviewRepository interviewRepository,
            ApplicationRepository applicationRepository,
            Clock clock) {

        this.interviewRepository = interviewRepository;
        this.applicationRepository = applicationRepository;
        this.clock = clock;
    }


    // Company: userId always comes from the JWT

    @Transactional
    public CompanyInterviewResponse schedule(
            Long userId,
            Long applicationId,
            InterviewRequest request) {

        // Waits for a withdrawal or decision in progress, then sees the new status.
        Application application = applicationRepository
                .lockByCompanyUser(applicationId, userId)
                .orElseThrow(this::applicationNotFound);

        if (application.getStatus() != ApplicationStatus.SHORTLISTED) {
            throw error(
                HttpStatus.CONFLICT,
                "Interviews can be scheduled only for shortlisted applicants"
            );
        }

        Interview interview = new Interview(application);

        updateFields(interview, request);

        return toCompanyResponse(interviewRepository.save(interview));
    }

    @Transactional
    public CompanyInterviewResponse reschedule(
            Long userId,
            Long id,
            InterviewRequest request) {

        Interview interview = lockOwned(userId, id);

        if (interview.getStatus() != InterviewStatus.SCHEDULED) {
            throw error(
                HttpStatus.CONFLICT,
                "This interview is " + label(interview.getStatus())
                    + " and cannot be rescheduled"
            );
        }

        updateFields(interview, request);

        return toCompanyResponse(interview);
    }

    @Transactional
    public CompanyInterviewResponse complete(Long userId, Long id, String feedback) {

        Interview interview = lockOwned(userId, id);

        requireMove(interview, InterviewStatus.COMPLETED);

        if (now().isBefore(interview.getScheduledAt())) {
            throw error(
                HttpStatus.CONFLICT,
                "An interview cannot be completed before its scheduled time"
            );
        }

        interview.setStatus(InterviewStatus.COMPLETED);
        interview.setFeedback(TextUtils.trimToNull(feedback));

        return toCompanyResponse(interview);
    }

    @Transactional
    public CompanyInterviewResponse cancel(Long userId, Long id) {

        Interview interview = lockOwned(userId, id);

        requireMove(interview, InterviewStatus.CANCELLED);

        interview.setStatus(InterviewStatus.CANCELLED);

        return toCompanyResponse(interview);
    }

    @Transactional(readOnly = true)
    public List<CompanyInterviewResponse> getCompanyInterviews(Long userId) {

        return interviewRepository.findAllByCompanyUser(userId)
                .stream()
                .map(this::toCompanyResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public CompanyInterviewResponse getCompanyInterview(Long userId, Long id) {

        return toCompanyResponse(
            orNotFound(interviewRepository.findByCompanyUser(id, userId))
        );
    }

    @Transactional(readOnly = true)
    public List<CompanyInterviewResponse> getApplicationInterviews(
            Long userId,
            Long applicationId) {

        // Without this, another company's application would look like one with no interviews.
        applicationRepository.findByCompanyUser(applicationId, userId)
                .orElseThrow(this::applicationNotFound);

        return interviewRepository
                .findAllByApplicationAndCompanyUser(applicationId, userId)
                .stream()
                .map(this::toCompanyResponse)
                .toList();
    }


    // Student: read only

    @Transactional(readOnly = true)
    public List<StudentInterviewResponse> getStudentInterviews(Long userId) {

        LocalDate today = LocalDate.now(clock);

        return interviewRepository.findAllByStudentUser(userId)
                .stream()
                .map(interview -> StudentInterviewResponse.of(interview, today))
                .toList();
    }

    @Transactional(readOnly = true)
    public StudentInterviewResponse getStudentInterview(Long userId, Long id) {

        return StudentInterviewResponse.of(
            orNotFound(interviewRepository.findByStudentUser(id, userId)),
            LocalDate.now(clock)
        );
    }


    // TPO: read only

    @Transactional(readOnly = true)
    public List<TpoInterviewResponse> getAllInterviews() {

        return interviewRepository.findAllWithDetails()
                .stream()
                .map(TpoInterviewResponse::of)
                .toList();
    }

    @Transactional(readOnly = true)
    public TpoInterviewResponse getInterview(Long id) {

        return TpoInterviewResponse.of(
            orNotFound(interviewRepository.findWithDetails(id))
        );
    }


    // Rules

    /** Locks the application, then the interview. The interview is read only after both locks. */
    private Interview lockOwned(Long userId, Long id) {

        if (applicationRepository.lockByInterviewAndCompanyUser(id, userId).isEmpty()) {
            throw interviewNotFound();
        }

        return orNotFound(interviewRepository.findByIdForUpdate(id));
    }

    private void requireMove(Interview interview, InterviewStatus next) {

        if (!interview.getStatus().canMoveTo(next)) {
            throw error(
                HttpStatus.CONFLICT,
                "This interview is " + label(interview.getStatus())
                    + " and cannot be changed to " + label(next)
            );
        }
    }

    private void updateFields(Interview interview, InterviewRequest request) {

        // "  Technical   Round 1 " is stored as "Technical Round 1".
        String roundName = request.roundName().trim().replaceAll("\\s+", " ");
        LocalDateTime scheduledAt = request.scheduledAt().truncatedTo(ChronoUnit.MINUTES);
        String venue = TextUtils.trimToNull(request.venue());
        String meetingLink = TextUtils.trimToNull(request.meetingLink());

        requireValid(interview, scheduledAt, request.mode(), venue, meetingLink);
        requireUniqueRound(interview, roundName);

        interview.setRoundName(roundName);
        interview.setScheduledAt(scheduledAt);
        interview.setMode(request.mode());
        interview.setVenue(venue);
        interview.setMeetingLink(meetingLink);
    }

    private void requireValid(
            Interview interview,
            LocalDateTime scheduledAt,
            InterviewMode mode,
            String venue,
            String meetingLink) {

        Map<String, String> errors = new LinkedHashMap<>();

        // An unchanged time may have passed, so a wrong link can still be corrected
        // when the interview is about to begin.
        if (!scheduledAt.equals(interview.getScheduledAt())
                && !scheduledAt.isAfter(now())) {

            errors.put("scheduledAt", "The interview must be in the future");
        }

        if (mode == InterviewMode.ONLINE) {
            if (meetingLink == null) {
                errors.put("meetingLink", "Add a meeting link for an online interview");
            }
            if (venue != null) {
                errors.put("venue", "An online interview does not have a venue");
            }
        } else {
            if (venue == null) {
                errors.put("venue", "Add a venue for an offline interview");
            }
            if (meetingLink != null) {
                errors.put("meetingLink", "An offline interview does not have a meeting link");
            }
        }

        if (!errors.isEmpty()) {
            throw new InvalidFieldsException("Check the interview details", errors);
        }
    }

    /**
     * Safe without a unique constraint because the application is locked, so no
     * other request can add or rename a round for it before this one commits.
     */
    private void requireUniqueRound(Interview interview, String roundName) {

        boolean taken = interviewRepository
                .findAllByApplication_IdAndStatus(
                    interview.getApplication().getId(), InterviewStatus.SCHEDULED
                )
                .stream()
                .anyMatch(other -> !other.getId().equals(interview.getId())
                        && other.getRoundName().equalsIgnoreCase(roundName));

        if (taken) {
            throw error(
                HttpStatus.CONFLICT,
                roundName + " is already scheduled for this applicant"
            );
        }
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private String label(InterviewStatus status) {
        return status.name().toLowerCase(Locale.ROOT);
    }

    /** 404 rather than 403, so nobody can learn which interview IDs exist. */
    private Interview orNotFound(Optional<Interview> interview) {
        return interview.orElseThrow(this::interviewNotFound);
    }

    private ResponseStatusException interviewNotFound() {
        return error(HttpStatus.NOT_FOUND, "Interview not found");
    }

    private ResponseStatusException applicationNotFound() {
        return error(HttpStatus.NOT_FOUND, "Application not found");
    }

    private ResponseStatusException error(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }

    private CompanyInterviewResponse toCompanyResponse(Interview interview) {
        return CompanyInterviewResponse.of(interview, now());
    }
}
