package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.DriveResponse;
import com.iiitbasar.placement.dto.JobRequest;
import com.iiitbasar.placement.dto.JobResponse;
import com.iiitbasar.placement.dto.StudentJobResponse;
import com.iiitbasar.placement.entity.Application;
import com.iiitbasar.placement.entity.Job;
import com.iiitbasar.placement.entity.PlacementDrive;
import com.iiitbasar.placement.entity.Student;
import com.iiitbasar.placement.enums.JobStatus;
import com.iiitbasar.placement.exception.InvalidFieldsException;
import com.iiitbasar.placement.repository.ApplicationRepository;
import com.iiitbasar.placement.repository.JobRepository;
import com.iiitbasar.placement.repository.PlacementDriveRepository;
import com.iiitbasar.placement.repository.StudentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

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
    private final CompanyService companyService;
    private final EligibilityService eligibilityService;

    public JobService(
            JobRepository jobRepository,
            PlacementDriveRepository driveRepository,
            StudentRepository studentRepository,
            ApplicationRepository applicationRepository,
            CompanyService companyService,
            EligibilityService eligibilityService) {

        this.jobRepository = jobRepository;
        this.driveRepository = driveRepository;
        this.studentRepository = studentRepository;
        this.applicationRepository = applicationRepository;
        this.companyService = companyService;
        this.eligibilityService = eligibilityService;
    }


    // Company: userId always comes from the JWT

    @Transactional
    public JobResponse createJob(Long userId, JobRequest request) {

        Job job = new Job();

        job.setCompany(companyService.findByUserId(userId));
        job.setStatus(JobStatus.DRAFT);

        updateFields(job, request);

        return toJobResponse(jobRepository.save(job));
    }

    @Transactional(readOnly = true)
    public List<JobResponse> getCompanyJobs(Long userId) {

        return jobRepository.findAllOwnedBy(userId)
                .stream()
                .map(this::toJobResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public JobResponse getCompanyJob(Long userId, Long jobId) {

        return toJobResponse(orNotFound(jobRepository.findOwned(jobId, userId)));
    }

    @Transactional
    public JobResponse updateJob(Long userId, Long jobId, JobRequest request) {

        Job job = orNotFound(jobRepository.findOwnedForUpdate(jobId, userId));

        requireStatus(job, JobStatus.DRAFT, "Only draft jobs can be edited");

        updateFields(job, request);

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

        return toJobResponse(job);
    }

    @Transactional
    public JobResponse closeJob(Long userId, Long jobId) {

        Job job = orNotFound(jobRepository.findOwnedForUpdate(jobId, userId));

        requireStatus(job, JobStatus.PUBLISHED, "Only published jobs can be closed");

        job.setStatus(JobStatus.CLOSED);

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

        boolean placed = applicationRepository.isPlaced(userId);

        return jobs.stream()
                .map(job -> toStudentJobResponse(
                    job, student, applicationsByJob.get(job.getId()), placed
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
            job, student, application, applicationRepository.isPlaced(userId)
        );
    }


    // TPO

    @Transactional(readOnly = true)
    public List<JobResponse> getAllJobs() {

        return jobRepository.findAllWithCompany()
                .stream()
                .map(this::toJobResponse)
                .toList();
    }

    /** Also used for the owning company. PlacementDriveService checks access first. */
    @Transactional(readOnly = true)
    public List<JobResponse> getDriveJobs(Long driveId) {

        return jobRepository.findAllInDrive(driveId)
                .stream()
                .map(this::toJobResponse)
                .toList();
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
        job.setGraduationYear(request.graduationYear());
        job.setSalary(request.salary());
        job.setApplicationDeadline(request.applicationDeadline());
        job.setDrive(findDrive(job, request.driveId()));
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


    // Convert Entity to DTO

    private JobResponse toJobResponse(Job job) {

        return new JobResponse(
            job.getId(),
            job.getCompany().getCompanyName(),
            job.getTitle(),
            job.getDescription(),
            job.getLocation(),
            job.getMinimumCgpa(),
            job.getGraduationYear(),
            job.getSalary(),
            job.getApplicationDeadline(),
            job.getStatus(),
            eligibilityService.isPastDeadline(job),
            job.getCreatedAt(),
            toDriveResponse(job)
        );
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
            boolean placed) {

        return new StudentJobResponse(
            job.getId(),
            job.getCompany().getCompanyName(),
            job.getTitle(),
            job.getDescription(),
            job.getLocation(),
            job.getMinimumCgpa(),
            job.getGraduationYear(),
            job.getSalary(),
            job.getApplicationDeadline(),
            eligibilityService.check(student, job, placed),
            application == null ? null : application.getId(),
            application == null ? null : application.getStatus(),
            toDriveResponse(job)
        );
    }
}
