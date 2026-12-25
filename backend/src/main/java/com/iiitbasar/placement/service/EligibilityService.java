package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.EligibilityResponse;
import com.iiitbasar.placement.entity.Job;
import com.iiitbasar.placement.entity.PlacementDrive;
import com.iiitbasar.placement.entity.Student;
import com.iiitbasar.placement.enums.JobStatus;
import com.iiitbasar.placement.enums.VerificationStatus;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The only place that decides whether a student may apply for a job.
 * ApplicationService calls check() again when a student applies, so an
 * eligibility value shown earlier in the browser is never trusted.
 */
@Service
public class EligibilityService {

    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private final Clock clock;

    public EligibilityService(Clock clock) {
        this.clock = clock;
    }

    public LocalDate today() {
        return LocalDate.now(clock);
    }

    /** The deadline day itself still counts as open. */
    public boolean isPastDeadline(Job job) {
        return job.getApplicationDeadline() != null
                && job.getApplicationDeadline().isBefore(today());
    }

    public boolean isOpen(Job job) {
        return job.getStatus() == JobStatus.PUBLISHED
                && job.getApplicationDeadline() != null
                && !isPastDeadline(job)
                && driveProblem(job).isEmpty();
    }

    /** The registration deadline day itself still counts as open. */
    public boolean isRegistrationOpen(PlacementDrive drive) {
        return problemWith(drive).isEmpty();
    }

    /** Why the job's drive stops new applications. Empty if it does not, or there is no drive. */
    public Optional<String> driveProblem(Job job) {
        return job.getDrive() == null
                ? Optional.empty()
                : problemWith(job.getDrive());
    }

    private Optional<String> problemWith(PlacementDrive drive) {

        LocalDate deadline = drive.getRegistrationDeadline();

        return switch (drive.getStatus()) {
            case CANCELLED -> Optional.of("The placement drive for this job was cancelled");
            case COMPLETED -> Optional.of("The placement drive for this job is completed");
            case SCHEDULED, ONGOING -> deadline != null && deadline.isBefore(today())
                    ? Optional.of("Registration for this placement drive closed on "
                            + DATE.format(deadline))
                    : Optional.empty();
        };
    }

    /**
     * @param student null when the user has not created a profile yet
     * @param placed true when a company has already selected the student for any job
     */
    public EligibilityResponse check(Student student, Job job, boolean placed) {

        List<String> reasons = new ArrayList<>();

        // A drive problem is more useful to the student than the general message.
        if (!isOpen(job)) {
            reasons.add(driveProblem(job)
                    .orElse("This job is not open for applications"));
        }

        // cgpa is nullable in the database, so an existing row can still be incomplete.
        boolean profileComplete =
                student != null && student.getCgpa() != null;

        if (!profileComplete) {
            reasons.add("Complete your student profile to be considered");
            return new EligibilityResponse(false, false, false, false, reasons);
        }

        boolean verified =
                student.getVerificationStatus() == VerificationStatus.VERIFIED;

        // One student, one placement. No other reason matters then.
        if (placed) {
            return new EligibilityResponse(false, true, verified, true, List.of(
                "You are already placed through campus placement, so you cannot apply for more jobs"
            ));
        }

        if (!verified) {
            reasons.add(student.getVerificationStatus() == VerificationStatus.REJECTED
                    ? "The placement office returned your profile. Correct it and submit it again"
                    : "Your profile is waiting for verification by the placement office");
        }

        // compareTo ignores scale: 8.0 and 8.00 are the same mark, but equals() says they differ.
        if (job.getMinimumCgpa() != null
                && student.getCgpa().compareTo(job.getMinimumCgpa()) < 0) {

            reasons.add("Minimum CGPA required is "
                    + job.getMinimumCgpa().toPlainString()
                    + "; yours is "
                    + student.getCgpa().toPlainString());
        }

        if (job.getGraduationYear() != null
                && !job.getGraduationYear().equals(student.getGraduationYear())) {

            reasons.add("Open to " + job.getGraduationYear()
                    + " graduates only; your graduation year is "
                    + student.getGraduationYear());
        }

        return new EligibilityResponse(reasons.isEmpty(), true, verified, false, reasons);
    }
}
