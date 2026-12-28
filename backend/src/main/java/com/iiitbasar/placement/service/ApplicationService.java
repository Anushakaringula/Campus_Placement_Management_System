package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.ApplicantResponse;
import com.iiitbasar.placement.dto.ApplicationRequest;
import com.iiitbasar.placement.dto.EligibilityResponse;
import com.iiitbasar.placement.dto.StudentApplicationResponse;
import com.iiitbasar.placement.dto.SubmittedResume;
import com.iiitbasar.placement.entity.Application;
import com.iiitbasar.placement.entity.Interview;
import com.iiitbasar.placement.entity.Job;
import com.iiitbasar.placement.entity.PlacementPolicy;
import com.iiitbasar.placement.entity.Resume;
import com.iiitbasar.placement.entity.Student;
import com.iiitbasar.placement.entity.User;
import com.iiitbasar.placement.enums.ApplicationStatus;
import com.iiitbasar.placement.enums.AuditAction;
import com.iiitbasar.placement.enums.InterviewStatus;
import com.iiitbasar.placement.enums.JobStatus;
import com.iiitbasar.placement.enums.OfferStatus;
import com.iiitbasar.placement.exception.DatabaseErrors;
import com.iiitbasar.placement.exception.InvalidFieldsException;
import com.iiitbasar.placement.repository.ApplicationRepository;
import com.iiitbasar.placement.repository.InterviewRepository;
import com.iiitbasar.placement.repository.JobRepository;
import com.iiitbasar.placement.repository.OfferRepository;
import com.iiitbasar.placement.repository.PlacementDriveRepository;
import com.iiitbasar.placement.repository.ResumeRepository;
import com.iiitbasar.placement.repository.StudentRepository;
import com.iiitbasar.placement.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * Locking rules:
 * - Applying takes a shared lock on the job row. Students do not block each
 *   other, but closing the job and applying to it cannot overlap.
 * - Every status change takes an exclusive lock on the application row. A final
 *   status then cancels the interviews still scheduled, in the same transaction.
 * - Applying first takes a shared lock on the placement policy, so the policy cannot change between
 *   the eligibility check and the commit.
 * - Applying also takes a shared lock on the student row, so the profile cannot
 *   be edited or returned by the TPO between the eligibility check and the commit,
 *   and the chosen resume cannot be deleted.
 * - Selecting an applicant locks the student row first. Applying waits for it, so
 *   a student cannot slip in one more application while being placed.
 * - If the job is in a placement drive, applying takes a shared lock on the drive
 *   row too, so the drive cannot be cancelled, completed or edited in between.
 * - Shortlisting and selecting take a shared lock on the job row, because they depend on its
 *   recruitment rounds. Opening and publishing a round lock the job row exclusively.
 * - When more than one is needed, the order is always policy, student, job,
 *   drive, slot, booking request, application, interview, offer. Everything that locks these rows must follow it, so two
 *   transactions can never wait for each other in a circle.
 */
@Service
public class ApplicationService {

    private static final String ALREADY_APPLIED = "You have already applied for this job";

    private final ApplicationRepository applicationRepository;
    private final InterviewRepository interviewRepository;
    private final JobRepository jobRepository;
    private final PlacementDriveRepository driveRepository;
    private final StudentRepository studentRepository;
    private final ResumeRepository resumeRepository;
    private final OfferRepository offerRepository;
    private final UserRepository userRepository;
    private final EligibilityService eligibilityService;
    private final PolicyGate policyGate;
    private final RoundGate roundGate;
    private final AuditService auditService;
    private final PlacementNotifier notifier;
    private final Clock clock;

    public ApplicationService(
            ApplicationRepository applicationRepository,
            InterviewRepository interviewRepository,
            JobRepository jobRepository,
            PlacementDriveRepository driveRepository,
            StudentRepository studentRepository,
            ResumeRepository resumeRepository,
            OfferRepository offerRepository,
            UserRepository userRepository,
            EligibilityService eligibilityService,
            PolicyGate policyGate,
            RoundGate roundGate,
            AuditService auditService,
            PlacementNotifier notifier,
            Clock clock) {

        this.applicationRepository = applicationRepository;
        this.interviewRepository = interviewRepository;
        this.jobRepository = jobRepository;
        this.driveRepository = driveRepository;
        this.studentRepository = studentRepository;
        this.resumeRepository = resumeRepository;
        this.offerRepository = offerRepository;
        this.userRepository = userRepository;
        this.eligibilityService = eligibilityService;
        this.policyGate = policyGate;
        this.roundGate = roundGate;
        this.auditService = auditService;
        this.notifier = notifier;
        this.clock = clock;
    }


    // Student: userId always comes from the JWT

    @Transactional
    public StudentApplicationResponse apply(Long userId, Long jobId, ApplicationRequest request) {

        // The first lock. The policy stays the same until this application is saved.
        PlacementPolicy policy = policyGate.share();

        Student student = studentRepository.findByUserIdForShare(userId)
                .orElseThrow(() -> error(
                    HttpStatus.UNPROCESSABLE_CONTENT,
                    "Complete your student profile before applying"
                ));

        // The job cannot be closed between the checks below and the commit.
        Job job = jobRepository.findByIdForShare(jobId)
                .filter(found -> found.getStatus() != JobStatus.DRAFT)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Job not found"));

        // Locked before its status and deadline are read below. getId() does not load the drive.
        if (job.getDrive() != null) {
            driveRepository.findByIdForShare(job.getDrive().getId());
        }

        eligibilityService.driveProblem(job).ifPresent(problem -> {
            throw error(HttpStatus.CONFLICT, problem);
        });

        if (!eligibilityService.isOpen(job)) {
            throw error(HttpStatus.CONFLICT, "This job is no longer open for applications");
        }

        EligibilityResponse eligibility = eligibilityService.check(
            student, job, policy, policyGate.standingOf(userId)
        );

        if (!eligibility.eligible()) {
            throw error(
                HttpStatus.UNPROCESSABLE_CONTENT,
                "You are not eligible for this job. "
                    + String.join(". ", eligibility.reasons())
            );
        }

        // Covers withdrawn applications too, so a student cannot apply again.
        if (applicationRepository.existsByStudent_IdAndJob_Id(student.getId(), jobId)) {
            throw error(HttpStatus.CONFLICT, ALREADY_APPLIED);
        }

        String resumeUrl = TextUtils.trimToNull(request.resumeUrl());
        Resume resume = submittedResume(userId, request.resumeId(), resumeUrl);

        try {
            Application application = applicationRepository.saveAndFlush(
                new Application(student, job, resume, resumeUrl)
            );

            auditService.recordCreated(
                userId, AuditAction.APPLICATION_SUBMITTED, application.getId(),
                auditLabel(application),
                AuditState.of("status", application.getStatus())
                    .with("resumeVersion", resume == null ? null : resume.getVersion())
                    .withHidden("resumeLink", application.getResumeUrl())
            );
            notifier.applicationReceived(application);

            return toStudentResponse(application);

        } catch (DataIntegrityViolationException ex) {

            // Two requests can both pass the check above. The database lets only one in.
            if (DatabaseErrors.violates(ex, Application.UNIQUE_STUDENT_JOB)) {
                throw error(HttpStatus.CONFLICT, ALREADY_APPLIED);
            }
            throw ex;
        }
    }

    /** The student row is locked, so the resume cannot be deleted before the commit. */
    private Resume submittedResume(Long userId, Long resumeId, String resumeUrl) {

        if (resumeId == null) {
            return null;
        }

        if (resumeUrl != null) {
            throw new InvalidFieldsException(
                "Validation failed", Map.of("resumeUrl", "Choose a saved resume or a link, not both")
            );
        }

        // The same answer for a resume that does not exist and for one of another student.
        return resumeRepository.findOwned(resumeId, userId)
                .orElseThrow(() -> new InvalidFieldsException(
                    "This resume is not available. Choose another one",
                    Map.of("resumeId", "Choose one of your resumes")
                ));
    }

    @Transactional(readOnly = true)
    public List<StudentApplicationResponse> getStudentApplications(Long userId) {

        return applicationRepository.findAllByStudentUser(userId)
                .stream()
                .map(this::toStudentResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public StudentApplicationResponse getStudentApplication(Long userId, Long id) {

        return toStudentResponse(
            orNotFound(applicationRepository.findByStudentUser(id, userId))
        );
    }

    @Transactional
    public StudentApplicationResponse withdraw(Long userId, Long id) {

        Application application =
                orNotFound(applicationRepository.lockByStudentUser(id, userId));

        changeStatus(userId, application, ApplicationStatus.WITHDRAWN);

        return toStudentResponse(application);
    }


    // Company: only applications for its own jobs are ever found

    @Transactional(readOnly = true)
    public List<ApplicantResponse> getCompanyApplications(Long userId) {

        return toApplicantResponses(applicationRepository.findAllByCompanyUser(userId));
    }

    @Transactional(readOnly = true)
    public List<ApplicantResponse> getJobApplications(Long userId, Long jobId) {

        // Without this, another company's job would look like a job with no applicants.
        if (jobRepository.findOwned(jobId, userId).isEmpty()) {
            throw error(HttpStatus.NOT_FOUND, "Job not found");
        }

        return toApplicantResponses(
            applicationRepository.findAllByJobAndCompanyUser(jobId, userId)
        );
    }

    @Transactional(readOnly = true)
    public ApplicantResponse getCompanyApplication(Long userId, Long id) {

        return toApplicantResponse(
            orNotFound(applicationRepository.findByCompanyUser(id, userId))
        );
    }

    @Transactional
    public ApplicantResponse shortlist(Long userId, Long id) {

        shareJob(id, userId).ifPresent(roundGate::requireCanJoin);

        Application application = orNotFound(applicationRepository.lockByCompanyUser(id, userId));

        changeStatus(userId, application, ApplicationStatus.SHORTLISTED);
        roundGate.joinOpenRound(application.getJob().getId(), List.of(application));

        return toApplicantResponse(application);
    }

    /** All or nothing. Returns every applicant of the job, so the page can show the new list. */
    @Transactional
    public List<ApplicantResponse> shortlistMany(Long userId, Long jobId, Set<Long> ids) {

        jobRepository.findOwned(jobId, userId)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Job not found"));
        jobRepository.findByIdForShare(jobId);
        roundGate.requireCanJoin(jobId);

        List<Application> applications = lockAll(jobId, ids);

        requireAll(applications, "Nobody was shortlisted. ", application ->
            application.getStatus().canMoveTo(ApplicationStatus.SHORTLISTED)
                ? null
                : "is " + label(application.getStatus()));

        applications.forEach(application ->
            changeStatus(userId, application, ApplicationStatus.SHORTLISTED)
        );
        roundGate.joinOpenRound(jobId, applications);

        return getJobApplications(userId, jobId);
    }

    @Transactional
    public ApplicantResponse select(Long userId, Long id) {

        // From now on the student may count as placed, so applying waits for this.
        applicationRepository.findStudentIdByCompanyUser(id, userId)
                .ifPresent(studentRepository::findByIdForUpdate);
        shareJob(id, userId);

        Application application = orNotFound(applicationRepository.lockByCompanyUser(id, userId));

        // The status is checked first: "already rejected" explains more than a missing round.
        requireMove(application, ApplicationStatus.SELECTED);
        roundGate.requireAllPassed(application);
        changeStatus(userId, application, ApplicationStatus.SELECTED);

        return toApplicantResponse(application);
    }

    /**
     * All or nothing. Everybody is checked again here, whatever the page showed: the application must
     * be shortlisted, and every mandatory round must have a published pass.
     */
    @Transactional
    public List<ApplicantResponse> selectMany(Long userId, Long jobId, Set<Long> ids) {

        // The students may count as placed from now on. As in select(), they are locked before job and applications.
        Set<Long> studentIds = applicationRepository.findStudentIdsByJobAndCompanyUser(ids, jobId, userId);
        if (studentIds.size() != ids.size()) {
            throw error(HttpStatus.NOT_FOUND, "Application not found");
        }
        studentRepository.lockAll(studentIds);
        jobRepository.findByIdForShare(jobId);

        List<Application> applications = lockAll(jobId, ids);

        requireAll(applications, "Nobody was selected. ", application ->
            application.getStatus().canMoveTo(ApplicationStatus.SELECTED)
                ? null
                : "is " + label(application.getStatus()));

        Set<Long> notReady = applicationRepository.findNotReadyToSelect(ids);
        requireAll(applications, "Nobody was selected. ", application ->
            notReady.contains(application.getId()) ? "has not passed every mandatory round" : null);

        applications.forEach(application ->
            changeStatus(userId, application, ApplicationStatus.SELECTED)
        );

        return getJobApplications(userId, jobId);
    }

    @Transactional
    public ApplicantResponse reject(Long userId, Long id, String reason) {

        Application application = orNotFound(applicationRepository.lockByCompanyUser(id, userId));

        saveRejection(userId, application, reason.trim());
        afterChange(userId, application);

        return toApplicantResponse(application);
    }


    // For RoundService. The caller has locked the job and the applications, and tells the students.

    /** A candidate who did not pass a mandatory round is out of the process. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void rejectAfterRound(Long userId, List<Application> applications, String reason) {

        for (Application application : applications) {
            saveRejection(userId, application, reason);
        }

        cancelInterviewsAfterRound(userId, applications, reason);
    }

    /**
     * The only way back from REJECTED. RoundCorrectionService has checked that a wrong round result
     * caused the rejection. Interviews that were cancelled with it stay cancelled.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void reopenAfterCorrection(Long userId, Application application, String reason) {

        if (application.getStatus() != ApplicationStatus.REJECTED) {
            throw new IllegalStateException("Application " + application.getId() + " is not rejected");
        }

        application.reopen();

        auditService.recordChange(
            userId, AuditAction.APPLICATION_REOPENED, application.getId(), auditLabel(application),
            AuditState.of("status", ApplicationStatus.REJECTED),
            AuditState.of("status", ApplicationStatus.SHORTLISTED).with("reason", reason)
        );
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelInterviewsAfterRound(Long userId, List<Application> applications, String reason) {
        cancelScheduledInterviews(userId, applications, reason, false);
    }

    /** Only one round of a job is open, so all interviews still scheduled belong to it. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelInterviewsOfCancelledRound(Long userId, List<Application> applications, String reason) {
        cancelScheduledInterviews(userId, applications, reason, true);
    }


    // TPO: read only

    @Transactional(readOnly = true)
    public List<ApplicantResponse> getAllApplications() {

        return toApplicantResponses(applicationRepository.findAllWithDetails());
    }

    @Transactional(readOnly = true)
    public ApplicantResponse getApplication(Long id) {

        return toApplicantResponse(
            orNotFound(applicationRepository.findWithDetails(id))
        );
    }


    // Rules

    /** Empty if the application is not the company's. The query that locks it answers with a 404. */
    private Optional<Long> shareJob(Long id, Long userId) {

        Optional<Long> jobId = applicationRepository.findJobIdByCompanyUser(id, userId);
        jobId.ifPresent(jobRepository::findByIdForShare);

        return jobId;
    }

    /** Several applications with their students. They must all exist and belong to the job. */
    private List<Application> lockAll(Long jobId, Set<Long> ids) {

        List<Application> applications = applicationRepository.lockAllInJob(jobId, ids);

        if (applications.size() != ids.size()) {
            throw error(HttpStatus.NOT_FOUND, "Application not found");
        }
        applicationRepository.findAllWithStudents(ids);

        return applications;
    }

    /** `problem` returns null if an application is fine. One problem refuses all of them. */
    private void requireAll(
            List<Application> applications, String start, Function<Application, String> problem) {

        List<String> problems = applications.stream()
                .filter(application -> problem.apply(application) != null)
                .map(application -> application.getStudent().getUser().getName()
                    + " (" + application.getStudent().getRollNumber() + ") " + problem.apply(application))
                .toList();

        if (!problems.isEmpty()) {
            throw error(
                HttpStatus.CONFLICT,
                start + String.join(", ", problems.subList(0, Math.min(3, problems.size())))
                    + (problems.size() > 3 ? " and " + (problems.size() - 3) + " more" : "")
            );
        }
    }

    private void requireMove(Application application, ApplicationStatus next) {

        if (!application.getStatus().canMoveTo(next)) {
            throw error(
                HttpStatus.CONFLICT,
                "This application is " + label(application.getStatus())
                    + " and cannot be changed to " + label(next)
            );
        }
    }

    /** The row must be locked, so the current status cannot change after it is checked. */
    private void changeStatus(Long userId, Application application, ApplicationStatus next) {

        ApplicationStatus current = application.getStatus();

        requireMove(application, next);
        application.setStatus(next);

        auditService.recordStatus(
            userId, auditAction(next), application.getId(), auditLabel(application), current, next
        );
        afterChange(userId, application);
    }

    /** Saves the reason with the application and in the audit log. The row must be locked. */
    private void saveRejection(Long userId, Application application, String reason) {

        ApplicationStatus current = application.getStatus();

        requireMove(application, ApplicationStatus.REJECTED);
        application.reject(reason, userRepository.getReferenceById(userId), LocalDateTime.now(clock));

        auditService.recordChange(
            userId, AuditAction.APPLICATION_REJECTED, application.getId(), auditLabel(application),
            AuditState.of("status", current),
            AuditState.of("status", ApplicationStatus.REJECTED).with("reason", reason)
        );
    }

    /** Tells the other side, and cancels the interviews of an application that has ended. */
    private void afterChange(Long userId, Application application) {

        ApplicationStatus next = application.getStatus();
        notifier.applicationChanged(application);

        // Scheduling an interview locks the same application row, so none can be added in between.
        // A student who withdraws knows it already. The company is told about the withdrawal.
        if (next.isFinal()) {
            cancelScheduledInterviews(
                userId, List.of(application), "The application was " + label(next),
                next != ApplicationStatus.WITHDRAWN
            );
        }
    }

    /** Each one gets its own audit record, so its history also shows why it was cancelled. */
    private void cancelScheduledInterviews(
            Long userId,
            List<Application> applications,
            String reason,
            boolean tellStudents) {

        List<Long> ids = applications.stream().map(Application::getId).toList();

        for (Interview interview : interviewRepository.findAllByApplication_IdInAndStatusOrderById(
                ids, InterviewStatus.SCHEDULED)) {

            interview.setStatus(InterviewStatus.CANCELLED);

            auditService.recordChange(
                userId, AuditAction.INTERVIEW_CANCELLED, interview.getId(), interview.auditLabel(),
                AuditState.of("status", InterviewStatus.SCHEDULED),
                AuditState.of("status", InterviewStatus.CANCELLED).with("reason", reason)
            );

            if (tellStudents) {
                notifier.interviewCancelled(interview);
            }
        }
    }

    private static AuditAction auditAction(ApplicationStatus next) {

        return switch (next) {
            case APPLIED -> AuditAction.APPLICATION_SUBMITTED;
            case SHORTLISTED -> AuditAction.APPLICATION_SHORTLISTED;
            case SELECTED -> AuditAction.APPLICATION_SELECTED;
            case REJECTED -> AuditAction.APPLICATION_REJECTED;
            case WITHDRAWN -> AuditAction.APPLICATION_WITHDRAWN;
        };
    }

    private static String auditLabel(Application application) {

        Job job = application.getJob();

        return application.getStudent().getUser().getName() + " for " + job.getTitle()
                + " (" + job.getCompany().getCompanyName() + ")";
    }

    private String label(ApplicationStatus status) {
        return status.name().toLowerCase(Locale.ROOT);
    }

    private Application orNotFound(Optional<Application> application) {

        return application.orElseThrow(() ->
            error(HttpStatus.NOT_FOUND, "Application not found")
        );
    }

    private ResponseStatusException error(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }


    // Convert Entity to DTO

    private StudentApplicationResponse toStudentResponse(Application application) {

        Job job = application.getJob();

        return new StudentApplicationResponse(
            application.getId(),
            job.getId(),
            job.getTitle(),
            job.getCompany().getCompanyName(),
            job.getLocation(),
            job.getSalary(),
            application.getAppliedAt(),
            application.getStatus(),
            SubmittedResume.of(application.getResume()),
            application.getResumeUrl()
        );
    }

    private List<ApplicantResponse> toApplicantResponses(List<Application> applications) {

        List<Long> shortlisted = applications.stream()
                .filter(application -> application.getStatus() == ApplicationStatus.SHORTLISTED)
                .map(Application::getId)
                .toList();

        Set<Long> notReady = shortlisted.isEmpty()
                ? Set.of()
                : applicationRepository.findNotReadyToSelect(shortlisted);
        Map<Long, OfferStatus> offers = newestOffers(applications);

        return applications.stream()
                .map(application -> toApplicantResponse(
                    application,
                    application.getStatus() == ApplicationStatus.SHORTLISTED
                        && !notReady.contains(application.getId()),
                    offers.get(application.getId())
                ))
                .toList();
    }

    /** Only selected applicants can have offers. Oldest first, so the newest one stays in the map. */
    private Map<Long, OfferStatus> newestOffers(List<Application> applications) {

        List<Long> selected = applications.stream()
                .filter(application -> application.getStatus() == ApplicationStatus.SELECTED)
                .map(Application::getId)
                .toList();

        Map<Long, OfferStatus> newest = new HashMap<>();
        LocalDateTime now = LocalDateTime.now(clock);

        if (!selected.isEmpty()) {
            offerRepository.findAllByApplication_IdInOrderById(selected)
                    .forEach(offer -> newest.put(offer.getApplication().getId(), offer.statusAt(now)));
        }
        return newest;
    }

    private ApplicantResponse toApplicantResponse(Application application) {
        return toApplicantResponses(List.of(application)).getFirst();
    }

    private ApplicantResponse toApplicantResponse(
            Application application, boolean readyToSelect, OfferStatus offerStatus) {

        Job job = application.getJob();
        Student student = application.getStudent();
        // The previous version of the backend can reopen an application without clearing the details.
        boolean rejected = application.getStatus() == ApplicationStatus.REJECTED;
        User rejectedBy = rejected ? application.getRejectedBy() : null;

        return new ApplicantResponse(
            application.getId(),
            job.getId(),
            job.getTitle(),
            job.getCompany().getCompanyName(),
            student.getUser().getName(),
            student.getUser().getEmail(),
            student.getRollNumber(),
            student.getBranch(),
            student.getStandardBranch() == null ? null : student.getStandardBranch().getName(),
            student.getCgpa(),
            student.getGraduationYear(),
            student.getDegree(),
            student.getTenthPercentage(),
            student.getPreDegreeQualification(),
            student.getPreDegreePercentage(),
            student.getActiveBacklogs(),
            student.getTotalBacklogs(),
            student.getSkills().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList(),
            ResumeService.submittedFileName(application),
            application.getResumeUrl(),
            application.getAppliedAt(),
            application.getStatus(),
            readyToSelect,
            offerStatus,
            rejected ? application.getRejectionReason() : null,
            rejectedBy == null ? null : rejectedBy.getName(),
            rejected ? application.getRejectedAt() : null
        );
    }
}
