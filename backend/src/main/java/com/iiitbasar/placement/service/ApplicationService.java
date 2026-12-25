package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.ApplicantResponse;
import com.iiitbasar.placement.dto.EligibilityResponse;
import com.iiitbasar.placement.dto.StudentApplicationResponse;
import com.iiitbasar.placement.entity.Application;
import com.iiitbasar.placement.entity.Job;
import com.iiitbasar.placement.entity.Student;
import com.iiitbasar.placement.enums.ApplicationStatus;
import com.iiitbasar.placement.enums.JobStatus;
import com.iiitbasar.placement.exception.DatabaseErrors;
import com.iiitbasar.placement.repository.ApplicationRepository;
import com.iiitbasar.placement.repository.InterviewRepository;
import com.iiitbasar.placement.repository.JobRepository;
import com.iiitbasar.placement.repository.PlacementDriveRepository;
import com.iiitbasar.placement.repository.StudentRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Locking rules:
 * - Applying takes a shared lock on the job row. Students do not block each
 *   other, but closing the job and applying to it cannot overlap.
 * - Every status change takes an exclusive lock on the application row. A final
 *   status then cancels the interviews still scheduled, in the same transaction.
 * - Applying also takes a shared lock on the student row, so the profile cannot
 *   be edited or returned by the TPO between the eligibility check and the commit.
 * - Selecting an applicant locks the student row first. Applying waits for it, so
 *   a student cannot slip in one more application while being placed.
 * - If the job is in a placement drive, applying takes a shared lock on the drive
 *   row too, so the drive cannot be cancelled, completed or edited in between.
 * - When more than one is needed, the order is always student, job, drive,
 *   slot, booking request, application, interview. Everything that locks these rows must follow it, so two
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
    private final EligibilityService eligibilityService;

    public ApplicationService(
            ApplicationRepository applicationRepository,
            InterviewRepository interviewRepository,
            JobRepository jobRepository,
            PlacementDriveRepository driveRepository,
            StudentRepository studentRepository,
            EligibilityService eligibilityService) {

        this.applicationRepository = applicationRepository;
        this.interviewRepository = interviewRepository;
        this.jobRepository = jobRepository;
        this.driveRepository = driveRepository;
        this.studentRepository = studentRepository;
        this.eligibilityService = eligibilityService;
    }


    // Student: userId always comes from the JWT

    @Transactional
    public StudentApplicationResponse apply(Long userId, Long jobId, String resumeUrl) {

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
            student, job, applicationRepository.isPlaced(userId)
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

        try {
            Application application = applicationRepository.saveAndFlush(
                new Application(student, job, TextUtils.trimToNull(resumeUrl))
            );
            return toStudentResponse(application);

        } catch (DataIntegrityViolationException ex) {

            // Two requests can both pass the check above. The database lets only one in.
            if (DatabaseErrors.violates(ex, Application.UNIQUE_STUDENT_JOB)) {
                throw error(HttpStatus.CONFLICT, ALREADY_APPLIED);
            }
            throw ex;
        }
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

        changeStatus(application, ApplicationStatus.WITHDRAWN);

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
        return changeByCompany(userId, id, ApplicationStatus.SHORTLISTED);
    }

    @Transactional
    public ApplicantResponse select(Long userId, Long id) {

        // From now on the student is placed and cannot apply for other jobs.
        applicationRepository.findStudentIdByCompanyUser(id, userId)
                .ifPresent(studentRepository::findByIdForUpdate);

        return changeByCompany(userId, id, ApplicationStatus.SELECTED);
    }

    @Transactional
    public ApplicantResponse reject(Long userId, Long id) {
        return changeByCompany(userId, id, ApplicationStatus.REJECTED);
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

    private ApplicantResponse changeByCompany(
            Long userId,
            Long id,
            ApplicationStatus next) {

        Application application =
                orNotFound(applicationRepository.lockByCompanyUser(id, userId));

        changeStatus(application, next);

        return toApplicantResponse(application);
    }

    /** The row must be locked, so the current status cannot change after it is checked. */
    private void changeStatus(Application application, ApplicationStatus next) {

        ApplicationStatus current = application.getStatus();

        if (!current.canMoveTo(next)) {
            throw error(
                HttpStatus.CONFLICT,
                "This application is " + label(current)
                    + " and cannot be changed to " + label(next)
            );
        }

        application.setStatus(next);

        // Scheduling an interview locks the same application row, so none can be added in between.
        if (next.isFinal()) {
            interviewRepository.cancelScheduled(application.getId());
        }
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
            application.getResumeUrl()
        );
    }

    private List<ApplicantResponse> toApplicantResponses(List<Application> applications) {

        return applications.stream()
                .map(this::toApplicantResponse)
                .toList();
    }

    private ApplicantResponse toApplicantResponse(Application application) {

        Job job = application.getJob();
        Student student = application.getStudent();

        return new ApplicantResponse(
            application.getId(),
            job.getId(),
            job.getTitle(),
            job.getCompany().getCompanyName(),
            student.getUser().getName(),
            student.getUser().getEmail(),
            student.getRollNumber(),
            student.getBranch(),
            student.getCgpa(),
            student.getGraduationYear(),
            application.getResumeUrl(),
            application.getAppliedAt(),
            application.getStatus()
        );
    }
}
