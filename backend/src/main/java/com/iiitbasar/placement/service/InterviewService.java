package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.CompanyInterviewResponse;
import com.iiitbasar.placement.dto.InterviewRequest;
import com.iiitbasar.placement.dto.StudentInterviewResponse;
import com.iiitbasar.placement.dto.TpoInterviewResponse;
import com.iiitbasar.placement.entity.Application;
import com.iiitbasar.placement.entity.Interview;
import com.iiitbasar.placement.enums.ApplicationStatus;
import com.iiitbasar.placement.enums.AuditAction;
import com.iiitbasar.placement.enums.InterviewMode;
import com.iiitbasar.placement.enums.InterviewStatus;
import com.iiitbasar.placement.exception.InvalidFieldsException;
import com.iiitbasar.placement.repository.ApplicationRepository;
import com.iiitbasar.placement.repository.InterviewRepository;
import com.iiitbasar.placement.repository.JobRepository;
import com.iiitbasar.placement.repository.StudentRepository;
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
 * Every change locks the application row first and the interview row second. Before them it takes a
 * shared lock on the job row, so its recruitment rounds cannot be opened or published in between.
 * Scheduling and rescheduling lock the student before all of them, so two companies cannot
 * choose overlapping times at the same moment.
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
    private final JobRepository jobRepository;
    private final StudentRepository studentRepository;
    private final RoundGate roundGate;
    private final AuditService auditService;
    private final PlacementNotifier notifier;
    private final Clock clock;

    public InterviewService(
            InterviewRepository interviewRepository,
            ApplicationRepository applicationRepository,
            JobRepository jobRepository,
            StudentRepository studentRepository,
            RoundGate roundGate,
            AuditService auditService,
            PlacementNotifier notifier,
            Clock clock) {

        this.interviewRepository = interviewRepository;
        this.applicationRepository = applicationRepository;
        this.jobRepository = jobRepository;
        this.studentRepository = studentRepository;
        this.roundGate = roundGate;
        this.auditService = auditService;
        this.notifier = notifier;
        this.clock = clock;
    }


    // Company: userId always comes from the JWT

    @Transactional
    public CompanyInterviewResponse schedule(
            Long userId,
            Long applicationId,
            InterviewRequest request) {

        applicationRepository.findStudentIdByCompanyUser(applicationId, userId)
                .ifPresent(studentRepository::findByIdForUpdate);
        shareJob(applicationRepository.findJobIdByCompanyUser(applicationId, userId));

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

        Interview interview = new Interview(application, roundGate.roundForInterview(application));

        updateFields(interview, request);

        interviewRepository.saveAndFlush(interview);

        auditService.recordCreated(
            userId, AuditAction.INTERVIEW_SCHEDULED, interview.getId(), interview.auditLabel(),
            auditState(interview)
        );
        notifier.interviewScheduled(interview);

        return toCompanyResponse(interview);
    }

    @Transactional
    public CompanyInterviewResponse reschedule(
            Long userId,
            Long id,
            InterviewRequest request) {

        applicationRepository.findStudentIdByInterviewAndCompanyUser(id, userId)
                .ifPresent(studentRepository::findByIdForUpdate);

        Interview interview = lockOwned(userId, id);

        if (interview.getStatus() != InterviewStatus.SCHEDULED) {
            throw error(
                HttpStatus.CONFLICT,
                "This interview is " + label(interview.getStatus())
                    + " and cannot be rescheduled"
            );
        }

        roundGate.requireInterviewCanChange(interview);

        AuditState before = auditState(interview);
        LocalDateTime previousTime = interview.getScheduledAt();

        updateFields(interview, request);
        interviewRepository.saveAndFlush(interview);

        boolean changed = auditService.recordChange(
            userId, AuditAction.INTERVIEW_RESCHEDULED, id, interview.auditLabel(),
            before, auditState(interview)
        );

        // A repeated request with the same details changes nothing, so nobody is told twice.
        if (changed) {
            notifier.interviewRescheduled(interview, previousTime);
        }

        return toCompanyResponse(interview);
    }

    @Transactional
    public CompanyInterviewResponse complete(Long userId, Long id, String feedback) {

        Interview interview = lockOwned(userId, id);

        requireMove(interview, InterviewStatus.COMPLETED);
        roundGate.requireInterviewCanChange(interview);

        if (now().isBefore(interview.getScheduledAt())) {
            throw error(
                HttpStatus.CONFLICT,
                "An interview cannot be completed before its scheduled time"
            );
        }

        interview.setStatus(InterviewStatus.COMPLETED);
        interview.setFeedback(TextUtils.trimToNull(feedback));

        // The feedback is private to the company, so the log shows only that there is some.
        AuditState after = AuditState.of("status", InterviewStatus.COMPLETED);
        if (interview.getFeedback() != null) {
            after.withHidden("feedback", interview.getFeedback());
        }
        auditService.recordChange(
            userId, AuditAction.INTERVIEW_COMPLETED, id, interview.auditLabel(),
            AuditState.of("status", InterviewStatus.SCHEDULED), after
        );

        return toCompanyResponse(interview);
    }

    @Transactional
    public CompanyInterviewResponse cancel(Long userId, Long id) {

        Interview interview = lockOwned(userId, id);

        requireMove(interview, InterviewStatus.CANCELLED);

        interview.setStatus(InterviewStatus.CANCELLED);

        auditService.recordStatus(
            userId, AuditAction.INTERVIEW_CANCELLED, id, interview.auditLabel(),
            InterviewStatus.SCHEDULED, InterviewStatus.CANCELLED
        );
        notifier.interviewCancelled(interview);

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

    private void shareJob(Optional<Long> jobId) {
        jobId.ifPresent(jobRepository::findByIdForShare);
    }

    /** Locks the job, the application, then the interview. The interview is read only after all locks. */
    private Interview lockOwned(Long userId, Long id) {

        shareJob(applicationRepository.findJobIdByInterviewAndCompanyUser(id, userId));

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
        String roundName = TextUtils.tidy(request.roundName());
        LocalDateTime scheduledAt = request.scheduledAt().truncatedTo(ChronoUnit.MINUTES);
        int minutes = request.durationMinutes() == null ? interview.getDurationMinutes() : request.durationMinutes();
        String venue = TextUtils.trimToNull(request.venue());
        String meetingLink = TextUtils.trimToNull(request.meetingLink());

        requireValid(interview, scheduledAt, request.mode(), venue, meetingLink);
        requireUniqueRound(interview, roundName);
        requireFreeTime(interview, scheduledAt, minutes);

        interview.setRoundName(roundName);
        interview.setScheduledAt(scheduledAt);
        interview.setDurationMinutes(minutes);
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

        PlaceRules.check(errors, "interview", mode, venue, meetingLink);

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

    /** The other interview may belong to another company, so nothing about it is said. */
    private void requireFreeTime(Interview interview, LocalDateTime start, int minutes) {

        boolean taken = interviewRepository.existsOverlap(
            interview.getApplication().getStudent().getId(), start, start.plusMinutes(minutes),
            interview.getId() == null ? 0 : interview.getId()
        );

        if (taken) {
            throw error(
                HttpStatus.CONFLICT,
                "This student already has an interview at that time. Choose another time"
            );
        }
    }

    /** Anyone with the meeting link could join, so only the fact that it changed is recorded. */
    private static AuditState auditState(Interview interview) {

        return AuditState.of("status", interview.getStatus())
                .with("roundName", interview.getRoundName())
                .with("scheduledAt", interview.getScheduledAt())
                .with("durationMinutes", interview.getDurationMinutes())
                .with("mode", interview.getMode())
                .with("venue", interview.getVenue())
                .withHidden("meetingLink", interview.getMeetingLink());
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
