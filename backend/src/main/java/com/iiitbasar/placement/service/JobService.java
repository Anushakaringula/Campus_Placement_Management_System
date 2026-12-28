package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.BranchResponse;
import com.iiitbasar.placement.dto.DriveResponse;
import com.iiitbasar.placement.dto.JobPlaces;
import com.iiitbasar.placement.dto.JobRequest;
import com.iiitbasar.placement.dto.JobResponse;
import com.iiitbasar.placement.dto.PlacementStanding;
import com.iiitbasar.placement.dto.StudentJobResponse;
import com.iiitbasar.placement.entity.Application;
import com.iiitbasar.placement.entity.Branch;
import com.iiitbasar.placement.entity.Job;
import com.iiitbasar.placement.entity.PlacementDrive;
import com.iiitbasar.placement.entity.PlacementPolicy;
import com.iiitbasar.placement.entity.Student;
import com.iiitbasar.placement.enums.AuditAction;
import com.iiitbasar.placement.enums.JobStatus;
import com.iiitbasar.placement.exception.InvalidFieldsException;
import com.iiitbasar.placement.repository.ApplicationRepository;
import com.iiitbasar.placement.repository.JobRepository;
import com.iiitbasar.placement.repository.OfferRepository;
import com.iiitbasar.placement.repository.PlacementDriveRepository;
import com.iiitbasar.placement.repository.StudentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class JobService {

    private final JobRepository jobRepository;
    private final PlacementDriveRepository driveRepository;
    private final StudentRepository studentRepository;
    private final ApplicationRepository applicationRepository;
    private final OfferRepository offerRepository;
    private final CompanyService companyService;
    private final BranchService branchService;
    private final EligibilityService eligibilityService;
    private final PolicyGate policyGate;
    private final AuditService auditService;
    private final PlacementNotifier notifier;
    private final Clock clock;

    public JobService(
            JobRepository jobRepository,
            PlacementDriveRepository driveRepository,
            StudentRepository studentRepository,
            ApplicationRepository applicationRepository,
            OfferRepository offerRepository,
            CompanyService companyService,
            BranchService branchService,
            EligibilityService eligibilityService,
            PolicyGate policyGate,
            AuditService auditService,
            PlacementNotifier notifier,
            Clock clock) {

        this.jobRepository = jobRepository;
        this.driveRepository = driveRepository;
        this.studentRepository = studentRepository;
        this.applicationRepository = applicationRepository;
        this.offerRepository = offerRepository;
        this.companyService = companyService;
        this.branchService = branchService;
        this.eligibilityService = eligibilityService;
        this.policyGate = policyGate;
        this.auditService = auditService;
        this.notifier = notifier;
        this.clock = clock;
    }


    // Company: userId always comes from the JWT

    @Transactional
    public JobResponse createJob(Long userId, JobRequest request) {

        Job job = new Job();

        job.setCompany(companyService.findByUserId(userId));
        job.setStatus(JobStatus.DRAFT);

        updateFields(job, request);

        jobRepository.save(job);

        auditService.recordCreated(
            userId, AuditAction.JOB_CREATED, job.getId(), auditLabel(job), auditState(job)
        );

        return toJobResponse(job);
    }

    @Transactional(readOnly = true)
    public List<JobResponse> getCompanyJobs(Long userId) {

        return toJobResponses(jobRepository.findAllOwnedBy(userId));
    }

    @Transactional(readOnly = true)
    public JobResponse getCompanyJob(Long userId, Long jobId) {

        return toJobResponse(orNotFound(jobRepository.findOwned(jobId, userId)));
    }

    @Transactional
    public JobResponse updateJob(Long userId, Long jobId, JobRequest request) {

        Job job = orNotFound(jobRepository.findOwnedForUpdate(jobId, userId));

        requireStatus(job, JobStatus.DRAFT, "Only draft jobs can be edited");

        AuditState before = auditState(job);

        updateFields(job, request);

        auditService.recordChange(
            userId, AuditAction.JOB_UPDATED, jobId, auditLabel(job), before, auditState(job)
        );

        return toJobResponse(job);
    }

    @Transactional
    public JobResponse publishJob(Long userId, Long jobId) {

        Job job = orNotFound(jobRepository.findOwnedForUpdate(jobId, userId));

        requireStatus(job, JobStatus.DRAFT, "Only draft jobs can be published");

        // Locked before it is checked, so the drive cannot end while the job is published.
        if (job.getDrive() != null) {
            driveRepository.findByIdForShare(job.getDrive().getId());
        }

        requirePublishable(job);

        job.setStatus(JobStatus.PUBLISHED);
        auditService.recordStatus(
            userId, AuditAction.JOB_PUBLISHED, jobId, auditLabel(job),
            JobStatus.DRAFT, JobStatus.PUBLISHED
        );
        notifier.jobPublished(job);

        return toJobResponse(job);
    }

    @Transactional
    public JobResponse closeJob(Long userId, Long jobId) {

        Job job = orNotFound(jobRepository.findOwnedForUpdate(jobId, userId));

        requireStatus(job, JobStatus.PUBLISHED, "Only published jobs can be closed");

        job.setStatus(JobStatus.CLOSED);
        auditService.recordStatus(
            userId, AuditAction.JOB_CLOSED, jobId, auditLabel(job),
            JobStatus.PUBLISHED, JobStatus.CLOSED
        );

        return toJobResponse(job);
    }

    /** The number may not go below the places that offers already use. */
    @Transactional
    public JobResponse changeVacancies(Long userId, Long jobId, int vacancies) {

        // OfferService.release() takes the same lock, so no offer can be added in between.
        Job job = orNotFound(jobRepository.findOwnedForUpdate(jobId, userId));

        LocalDateTime now = LocalDateTime.now(clock);
        offerRepository.lockOverdueOfJob(jobId, now);
        long used = offerRepository.countUsedPlaces(jobId, now);

        if (vacancies < used) {
            throw new InvalidFieldsException("Validation failed", Map.of(
                "vacancies", "Offers already use " + used + (used == 1 ? " place" : " places")
                    + ". Enter at least " + used
            ));
        }

        AuditState before = AuditState.of("vacancies", job.getVacancies());
        job.setVacancies(vacancies);

        auditService.recordChange(
            userId, AuditAction.JOB_VACANCIES_CHANGED, jobId, auditLabel(job),
            before, AuditState.of("vacancies", vacancies)
        );

        return toJobResponse(job);
    }


    // Student

    @Transactional(readOnly = true)
    public List<StudentJobResponse> getOpenJobs(Long userId) {

        return toStudentJobResponses(
            userId, jobRepository.findAllOpen(eligibilityService.today())
        );
    }

    /** Includes jobs the drive has closed, so the student can read the reason. */
    @Transactional(readOnly = true)
    public List<StudentJobResponse> getDriveJobsForStudent(Long userId, Long driveId) {

        return toStudentJobResponses(
            userId,
            jobRepository.findPublishedInDrive(driveId, eligibilityService.today())
        );
    }

    private List<StudentJobResponse> toStudentJobResponses(Long userId, List<Job> jobs) {

        // Loaded once and reused for every job in the list.
        Student student = studentRepository.findByUser_Id(userId).orElse(null);

        Map<Long, Application> applicationsByJob = applicationRepository
                .findAllByStudentUser(userId)
                .stream()
                .collect(Collectors.toMap(
                    application -> application.getJob().getId(),
                    Function.identity()
                ));

        PlacementPolicy policy = policyGate.current();
        PlacementStanding standing = policyGate.standingOf(userId);

        return jobs.stream()
                .map(job -> toStudentJobResponse(
                    job, student, applicationsByJob.get(job.getId()), policy, standing
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public StudentJobResponse getOpenJob(Long userId, Long jobId) {

        Job job = orNotFound(
            jobRepository.findPublished(jobId, eligibilityService.today())
        );

        Student student = studentRepository.findByUser_Id(userId).orElse(null);

        Application application = applicationRepository
                .findForJobByStudentUser(jobId, userId)
                .orElse(null);

        return toStudentJobResponse(
            job, student, application, policyGate.current(), policyGate.standingOf(userId)
        );
    }


    // TPO

    @Transactional(readOnly = true)
    public List<JobResponse> getAllJobs() {

        return toJobResponses(jobRepository.findAllWithCompany());
    }

    /** Also used for the owning company. PlacementDriveService checks access first. */
    @Transactional(readOnly = true)
    public List<JobResponse> getDriveJobs(Long driveId) {

        return toJobResponses(jobRepository.findAllInDrive(driveId));
    }


    // Rules

    /** 404 rather than 403, so a company cannot learn which job IDs exist. */
    private Job orNotFound(Optional<Job> job) {

        return job.orElseThrow(() ->
            new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Job not found"
            )
        );
    }

    private void requireStatus(Job job, JobStatus expected, String message) {

        if (job.getStatus() != expected) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, message);
        }
    }

    private void requirePublishable(Job job) {

        Map<String, String> errors = new LinkedHashMap<>();

        if (job.getDescription() == null) {
            errors.put("description", "Add a description");
        }

        if (job.getLocation() == null) {
            errors.put("location", "Add a location");
        }

        if (job.getSalary() == null) {
            errors.put("salary", "Add the annual salary");
        }

        if (job.getVacancies() == null) {
            errors.put("vacancies", "Add the number of vacancies");
        }

        if (job.getApplicationDeadline() == null) {
            errors.put("applicationDeadline", "Add an application deadline");

        } else if (eligibilityService.isPastDeadline(job)) {
            errors.put("applicationDeadline",
                    "The application deadline must be today or later");
        }

        eligibilityService.driveProblem(job)
                .ifPresent(problem -> errors.put("driveId", problem));

        if (!errors.isEmpty()) {
            throw new InvalidFieldsException(
                "This job is not ready to publish", errors
            );
        }
    }

    private void updateFields(Job job, JobRequest request) {

        job.setTitle(request.title().trim());
        job.setDescription(TextUtils.trimToNull(request.description()));
        job.setLocation(TextUtils.trimToNull(request.location()));
        job.setMinimumCgpa(request.minimumCgpa());
        job.setMinimumTenthPercentage(request.minimumTenthPercentage());
        job.setMinimumPreDegreePercentage(request.minimumPreDegreePercentage());
        job.setMaximumActiveBacklogs(request.maximumActiveBacklogs());
        job.setMaximumTotalBacklogs(request.maximumTotalBacklogs());
        job.setGraduationYears(orEmpty(request.graduationYears()));
        job.setEligibleBranches(
            branchService.findAll(orEmpty(request.eligibleBranches()), "eligibleBranches")
        );
        job.setRequiredSkills(TextUtils.tidySkills(orEmpty(request.requiredSkills())));
        job.setSalary(request.salary());
        job.setVacancies(request.vacancies());
        job.setApplicationDeadline(request.applicationDeadline());
        job.setDrive(findDrive(job, request.driveId()));
    }

    private static <T> List<T> orEmpty(List<T> values) {
        return values == null ? List.of() : values;
    }

    /** Only the company's own drives, and only while they are scheduled or ongoing. */
    private PlacementDrive findDrive(Job job, Long driveId) {

        if (driveId == null) {
            return null;
        }

        // Another company's drive and one that does not exist look the same.
        PlacementDrive drive = driveRepository.findByIdForShare(driveId)
                .filter(found -> found.getCompany().getId()
                        .equals(job.getCompany().getId()))
                .orElseThrow(() ->
                    new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Placement drive not found"
                    )
                );

        if (drive.getStatus().hasEnded()) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "This placement drive has ended. Choose another drive or none"
            );
        }

        return drive;
    }


    // Audit

    private static String auditLabel(Job job) {
        return job.getTitle() + " (" + job.getCompany().getCompanyName() + ")";
    }

    private static AuditState auditState(Job job) {

        return AuditState.of("status", job.getStatus())
                .with("title", job.getTitle())
                .with("description", job.getDescription())
                .with("location", job.getLocation())
                .with("salary", job.getSalary())
                .with("vacancies", job.getVacancies())
                .with("applicationDeadline", job.getApplicationDeadline())
                .with("minimumCgpa", job.getMinimumCgpa())
                .with("minimumTenthPercentage", job.getMinimumTenthPercentage())
                .with("minimumPreDegreePercentage", job.getMinimumPreDegreePercentage())
                .with("maximumActiveBacklogs", job.getMaximumActiveBacklogs())
                .with("maximumTotalBacklogs", job.getMaximumTotalBacklogs())
                .with("graduationYears", job.getGraduationYears())
                .with("eligibleBranches",
                        job.getEligibleBranches().stream().map(Branch::getCode).toList())
                .with("requiredSkills", job.getRequiredSkills())
                .with("driveId", job.getDrive() == null ? null : job.getDrive().getId());
    }


    // Convert Entity to DTO

    private JobResponse toJobResponse(Job job) {
        return toJobResponses(List.of(job)).getFirst();
    }

    private List<JobResponse> toJobResponses(List<Job> jobs) {

        // One query for the whole list.
        Map<Long, Long> placesUsed = jobs.isEmpty() ? Map.of() : offerRepository
                .countUsedPlaces(jobs.stream().map(Job::getId).toList(), LocalDateTime.now(clock))
                .stream()
                .collect(Collectors.toMap(JobPlaces::jobId, JobPlaces::used));

        return jobs.stream()
                .map(job -> toJobResponse(job, placesUsed.getOrDefault(job.getId(), 0L)))
                .toList();
    }

    private JobResponse toJobResponse(Job job, long placesUsed) {

        return new JobResponse(
            job.getId(),
            job.getCompany().getCompanyName(),
            job.getTitle(),
            job.getDescription(),
            job.getLocation(),
            job.getMinimumCgpa(),
            job.getMinimumTenthPercentage(),
            job.getMinimumPreDegreePercentage(),
            job.getMaximumActiveBacklogs(),
            job.getMaximumTotalBacklogs(),
            years(job),
            branches(job),
            skills(job),
            job.getSalary(),
            job.getVacancies(),
            placesUsed,
            job.getApplicationDeadline(),
            job.getStatus(),
            eligibilityService.isPastDeadline(job),
            job.getCreatedAt(),
            toDriveResponse(job)
        );
    }

    private static List<Integer> years(Job job) {
        return job.getGraduationYears().stream().sorted().toList();
    }

    private static List<BranchResponse> branches(Job job) {
        return job.getEligibleBranches().stream()
                .sorted(Comparator.comparing(Branch::getCode))
                .map(BranchResponse::of)
                .toList();
    }

    private static List<String> skills(Job job) {
        return job.getRequiredSkills().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    private DriveResponse toDriveResponse(Job job) {

        PlacementDrive drive = job.getDrive();

        return drive == null
                ? null
                : DriveResponse.of(drive, eligibilityService.isRegistrationOpen(drive));
    }

    private StudentJobResponse toStudentJobResponse(
            Job job,
            Student student,
            Application application,
            PlacementPolicy policy,
            PlacementStanding standing) {

        return new StudentJobResponse(
            job.getId(),
            job.getCompany().getCompanyName(),
            job.getTitle(),
            job.getDescription(),
            job.getLocation(),
            job.getMinimumCgpa(),
            job.getMinimumTenthPercentage(),
            job.getMinimumPreDegreePercentage(),
            job.getMaximumActiveBacklogs(),
            job.getMaximumTotalBacklogs(),
            years(job),
            branches(job),
            skills(job),
            job.getSalary(),
            job.getVacancies(),
            job.getApplicationDeadline(),
            eligibilityService.check(student, job, policy, standing),
            application == null ? null : application.getId(),
            application == null ? null : application.getStatus(),
            toDriveResponse(job)
        );
    }
}
