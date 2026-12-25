package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.EligibilityResponse;
import com.iiitbasar.placement.entity.Company;
import com.iiitbasar.placement.entity.Job;
import com.iiitbasar.placement.entity.PlacementDrive;
import com.iiitbasar.placement.entity.Student;
import com.iiitbasar.placement.entity.User;
import com.iiitbasar.placement.enums.DriveStatus;
import com.iiitbasar.placement.enums.JobStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

/** Pure unit tests: no Spring and no database. */
class EligibilityServiceTest {

    // 19:00 UTC on 9 January is already 00:30 on 10 January in India.
    private final EligibilityService service = new EligibilityService(
            Clock.fixed(Instant.parse("2027-01-09T19:00:00Z"), ZoneId.of("Asia/Kolkata")));

    private static final LocalDate TODAY_IN_INDIA = LocalDate.of(2027, 1, 10);

    @Test
    void eligibleWhenEveryRuleIsMet() {
        EligibilityResponse result = check(student("8.50", 2027), job("8.00", 2027));

        assertThat(result.eligible()).isTrue();
        assertThat(result.reasons()).isEmpty();
    }

    @Test
    void sameCgpaWithDifferentScaleIsEnough() {
        assertThat(check(student("8.0", 2027), job("8.00", null)).eligible()).isTrue();
    }

    @Test
    void nullRequirementsAreUnrestricted() {
        assertThat(check(student("0.00", 2050), job(null, null)).eligible()).isTrue();
    }

    @Test
    void everyFailedRuleIsReported() {
        EligibilityResponse result = check(student("7.99", 2026), job("8.00", 2027));

        assertThat(result.eligible()).isFalse();
        assertThat(result.profileComplete()).isTrue();
        assertThat(result.reasons()).containsExactly(
            "Minimum CGPA required is 8.00; yours is 7.99",
            "Open to 2027 graduates only; your graduation year is 2026");
    }

    @Test
    void missingProfileOrCgpaAsksForProfileCompletion() {
        for (Student student : new Student[] {null, student(null, 2027)}) {
            EligibilityResponse result = check(student, job(null, null));

            assertThat(result.eligible()).isFalse();
            assertThat(result.profileComplete()).isFalse();
            assertThat(result.reasons()).containsExactly("Complete your student profile to be considered");
        }
    }

    @Test
    void onlyVerifiedProfilesAreEligible() {
        Student student = student("9.00", 2027);
        assertThat(check(student, job("8.00", 2027)).profileVerified()).isTrue();

        student.markPending();
        EligibilityResponse pending = check(student, job("8.00", 2027));
        assertThat(pending.eligible()).isFalse();
        assertThat(pending.profileComplete()).isTrue();
        assertThat(pending.profileVerified()).isFalse();
        assertThat(pending.reasons()).containsExactly(
            "Your profile is waiting for verification by the placement office");

        student.markRejected(new User(), LocalDateTime.now(), "Wrong CGPA");
        assertThat(check(student, job("8.00", 2027)).reasons()).containsExactly(
            "The placement office returned your profile. Correct it and submit it again");
    }

    @Test
    void deadlineDayIsIncludedUsingTheDateInIndia() {
        Job job = job(null, null);

        job.setApplicationDeadline(TODAY_IN_INDIA);
        assertThat(service.isOpen(job)).isTrue();

        job.setApplicationDeadline(TODAY_IN_INDIA.minusDays(1));
        assertThat(service.isOpen(job)).isFalse();
        assertThat(check(student("9.00", 2027), job).eligible()).isFalse();
    }

    @Test
    void draftAndClosedJobsAreNeverEligible() {
        for (JobStatus status : new JobStatus[] {JobStatus.DRAFT, JobStatus.CLOSED}) {
            Job job = job(null, null);
            job.setStatus(status);

            assertThat(check(student("9.00", 2027), job).eligible()).isFalse();
        }
    }

    @Test
    void driveMustBeActiveAndWithinItsRegistrationDeadline() {
        PlacementDrive drive = new PlacementDrive(new Company());
        Job job = job(null, null);
        job.setDrive(drive);

        for (DriveStatus status : new DriveStatus[] {DriveStatus.SCHEDULED, DriveStatus.ONGOING}) {
            drive.setStatus(status);
            for (LocalDate open : new LocalDate[] {null, TODAY_IN_INDIA}) {
                drive.setRegistrationDeadline(open);
                assertThat(check(student("9.00", 2027), job).eligible()).isTrue();
            }
            drive.setRegistrationDeadline(TODAY_IN_INDIA.minusDays(1));
            assertThat(check(student("9.00", 2027), job).reasons())
                .containsExactly("Registration for this placement drive closed on 9 Jan 2027");
        }

        drive.setRegistrationDeadline(TODAY_IN_INDIA);
        drive.setStatus(DriveStatus.CANCELLED);
        assertThat(check(student("9.00", 2027), job).reasons())
            .containsExactly("The placement drive for this job was cancelled");
        drive.setStatus(DriveStatus.COMPLETED);
        assertThat(service.isOpen(job)).isFalse();
    }

    @Test
    void aPlacedStudentIsNeverEligibleAndSeesOnlyThatReason() {
        EligibilityResponse result = service.check(student("5.00", 2026), job("8.00", 2027), true);

        assertThat(result.eligible()).isFalse();
        assertThat(result.placed()).isTrue();
        assertThat(result.reasons()).containsExactly(
            "You are already placed through campus placement, so you cannot apply for more jobs");
    }

    private EligibilityResponse check(Student student, Job job) {
        return service.check(student, job, false);
    }

    private static Student student(String cgpa, int year) {
        Student student = new Student();
        student.setCgpa(cgpa == null ? null : new BigDecimal(cgpa));
        student.setGraduationYear(year);
        student.markVerified(new User(), LocalDateTime.now());
        return student;
    }

    private static Job job(String minimumCgpa, Integer year) {
        Job job = new Job();
        job.setStatus(JobStatus.PUBLISHED);
        job.setApplicationDeadline(TODAY_IN_INDIA.plusDays(5));
        job.setMinimumCgpa(minimumCgpa == null ? null : new BigDecimal(minimumCgpa));
        job.setGraduationYear(year);
        return job;
    }
}
