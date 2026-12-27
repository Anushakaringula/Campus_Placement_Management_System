package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.EligibilityResponse;
import com.iiitbasar.placement.dto.EligibilityCriterion;
import com.iiitbasar.placement.dto.PlacementStanding;
import com.iiitbasar.placement.entity.Branch;
import com.iiitbasar.placement.entity.Company;
import com.iiitbasar.placement.entity.Job;
import com.iiitbasar.placement.entity.PlacementDrive;
import com.iiitbasar.placement.entity.PlacementPolicy;
import com.iiitbasar.placement.entity.Student;
import com.iiitbasar.placement.entity.User;
import com.iiitbasar.placement.enums.DriveStatus;
import com.iiitbasar.placement.enums.EligibilityRule;
import com.iiitbasar.placement.enums.JobStatus;
import com.iiitbasar.placement.enums.PlacedStudentRule;
import com.iiitbasar.placement.enums.PlacementStart;
import com.iiitbasar.placement.enums.PreDegreeQualification;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static com.iiitbasar.placement.enums.EligibilityRule.*;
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
        EligibilityResponse result = service.check(student("5.00", 2026), job("8.00", 2027), new PlacementPolicy(), SELECTED);

        assertThat(result.eligible()).isFalse();
        assertThat(result.placed()).isTrue();
        assertThat(result.reasons()).containsExactly(
            "You are already placed through campus placement, so you cannot apply for more jobs");
    }

    // ---------- Rules added with migration 004 ----------

    private static final Branch CSE = new Branch("CSE", "Computer Science and Engineering");
    private static final Branch ECE = new Branch("ECE", "Electronics and Communication Engineering");

    @Test
    void missingDetailsDoNotMatterWhenTheJobDoesNotAskForThem() {
        EligibilityResponse result = check(student("8.50", 2027), job("8.00", 2027));

        assertThat(result.eligible()).isTrue();
        assertThat(result.criteria()).extracting(EligibilityCriterion::rule)
            .containsExactly(VERIFICATION, CGPA, GRADUATION_YEAR);
    }

    @Test
    void missingDetailsFailOnlyTheRulesThatNeedThem() {
        Job job = strictJob();
        EligibilityResponse result = check(student("8.50", 2027), job);

        assertThat(result.eligible()).isFalse();
        assertThat(result.criteria()).filteredOn(criterion -> !criterion.passed())
            .extracting(EligibilityCriterion::rule)
            .containsExactly(BRANCH, TENTH_PERCENTAGE, PRE_DEGREE_PERCENTAGE, ACTIVE_BACKLOGS, TOTAL_BACKLOGS, SKILLS);
        assertThat(result.criteria()).filteredOn(criterion -> !criterion.passed())
            .allMatch(criterion -> criterion.actual() == null);
        assertThat(result.reasons()).contains(
            "This job needs your 10th percentage. Add it to your profile",
            "This job needs your 12th, PUC or Diploma percentage. Add it to your profile");
    }

    @Test
    void valuesExactlyAtEveryLimitPass() {
        EligibilityResponse result = check(completeStudent(), strictJob());

        assertThat(result.reasons()).isEmpty();
        assertThat(result.eligible()).isTrue();
        assertThat(result.criteria()).hasSize(9).allMatch(EligibilityCriterion::passed);
        assertThat(criterion(result, TENTH_PERCENTAGE))
            .isEqualTo(new EligibilityCriterion(TENTH_PERCENTAGE, "10th percentage", "At least 60.00%", "60.0%", true));
        assertThat(criterion(result, ACTIVE_BACKLOGS).required()).isEqualTo("None");
        assertThat(criterion(result, TOTAL_BACKLOGS).required()).isEqualTo("At most 2");
        assertThat(criterion(result, SKILLS).actual()).isEqualTo("java, Spring Boot");
    }

    @Test
    void valuesJustBeyondEachLimitFailWithBothNumbers() {
        Student student = completeStudent();
        student.setStandardBranch(new Branch("MECH", "Mechanical Engineering"));
        student.setTenthPercentage(new BigDecimal("59.99"));
        student.setPreDegree(PreDegreeQualification.DIPLOMA, new BigDecimal("64.99"));
        student.setBacklogs(1, 3);
        student.setSkills(List.of("Java"));

        assertThat(check(student, strictJob()).reasons()).containsExactly(
            "Open to CSE, ECE only; your branch is MECH",
            "Minimum 10th percentage required is 60.00%; yours is 59.99%",
            "Minimum Diploma percentage required is 65%; yours is 64.99%",
            "At most 0 active backlogs allowed; you have 1",
            "At most 2 total backlogs allowed; you have 3",
            "Required skills not in your profile: Spring Boot");
    }

    @Test
    void theSameMinimumAppliesToEveryQualification() {
        for (PreDegreeQualification qualification : PreDegreeQualification.values()) {
            Student student = completeStudent();
            student.setPreDegree(qualification, new BigDecimal("65"));
            assertThat(check(student, strictJob()).eligible()).as(qualification.name()).isTrue();
        }
    }

    @Test
    void anyOfSeveralGraduationYearsIsAccepted() {
        Job job = job(null, null);
        job.setGraduationYears(List.of(2028, 2027));

        assertThat(check(student("8.50", 2028), job).eligible()).isTrue();
        assertThat(check(student("8.50", 2026), job).reasons())
            .containsExactly("Open to 2027, 2028 graduates only; your graduation year is 2026");
    }

    @Test
    void aPlacedStudentStillSeesTheWholeBreakdown() {
        EligibilityResponse result = service.check(completeStudent(), strictJob(), new PlacementPolicy(), SELECTED);

        assertThat(result.reasons()).hasSize(1);
        assertThat(result.criteria()).hasSize(10);
        assertThat(criterion(result, CAMPUS_SELECTION).passed()).isFalse();
    }

    // ---------- Placement policy, migration 011 ----------

    private static final PlacementStanding SELECTED = standing(0, 0, 0, null);

    private static PlacementStanding standing(int pending, int accepted, int declined, String best) {
        return new PlacementStanding(
            1L, 1, pending, accepted, declined, 0, 0, best == null ? null : new BigDecimal(best));
    }

    private static PlacementPolicy policy(PlacementStart start, PlacedStudentRule rule, Integer maximum) {
        PlacementPolicy policy = new PlacementPolicy();
        policy.setPlacementRules(start, rule, maximum);
        return policy;
    }

    private EligibilityResponse check(PlacementPolicy policy, PlacementStanding standing, String salary) {
        Job job = job("8.00", 2027);
        job.setSalary(salary == null ? null : new BigDecimal(salary));
        return service.check(student("9.00", 2027), job, policy, standing);
    }

    @Test
    void theStartOfThePolicyDecidesWhoIsPlaced() {
        PlacementPolicy fromSelection = policy(PlacementStart.SELECTION, PlacedStudentRule.NO_JOBS, null);
        PlacementPolicy fromAcceptance = policy(PlacementStart.OFFER_ACCEPTANCE, PlacedStudentRule.NO_JOBS, null);

        for (PlacementStanding open : List.of(
                standing(0, 0, 0, null), standing(1, 0, 0, null), standing(0, 0, 1, null))) {
            assertThat(check(fromSelection, open, "500000").eligible()).isFalse();
            EligibilityResponse free = check(fromAcceptance, open, "500000");
            assertThat(free.eligible()).as("%s", open).isTrue();
            assertThat(free.placed()).isFalse();
        }

        EligibilityResponse accepted = check(fromAcceptance, standing(1, 1, 1, "900000"), "500000");
        assertThat(accepted.eligible()).isFalse();
        assertThat(accepted.placed()).isTrue();
        assertThat(accepted.policyRestricted()).isTrue();
        assertThat(accepted.reasons()).containsExactly("You accepted an offer. You are already placed through "
            + "campus placement, so you cannot apply for more jobs");
        assertThat(criterion(accepted, CAMPUS_SELECTION).actual())
            .isEqualTo("Selected by 1 company. Offers: 1 waiting, 1 accepted, 1 declined");
    }

    @Test
    void placedStudentsCanApplyForDreamJobsOnly() {
        PlacementPolicy policy = policy(PlacementStart.OFFER_ACCEPTANCE, PlacedStudentRule.DREAM_JOBS, null);
        policy.setDream(new BigDecimal("1000000"), new BigDecimal("25"));
        PlacementStanding placed = standing(0, 1, 0, "900000.00");

        // 25% more than 9,00,000 is 11,25,000.
        assertThat(check(policy, placed, "1125000").eligible()).isTrue();
        assertThat(check(policy, placed, "1124999.99").reasons()).containsExactly(
            "You are already placed through campus placement, so you can apply only for dream jobs. Dream jobs pay at "
                + "least 25% more than your accepted package of ₹9,00,000, which is ₹11,25,000. "
                + "This job pays ₹11,24,999.99");
        assertThat(check(policy, placed, "999999").reasons()).hasSize(2);
        assertThat(check(policy, placed, null).reasons().getFirst()).endsWith("This job does not state its salary");

        // Everybody else can apply for any job.
        assertThat(check(policy, standing(1, 0, 0, null), "100000").eligible()).isTrue();
    }

    @Test
    void aDreamJobStillHasItsOwnRules() {
        PlacementPolicy policy = policy(PlacementStart.SELECTION, PlacedStudentRule.DREAM_JOBS, null);
        policy.setDream(new BigDecimal("1000000"), null);
        Job job = job("9.50", 2027);
        job.setSalary(new BigDecimal("1000000"));

        EligibilityResponse result = service.check(student("9.00", 2027), job, policy, SELECTED);
        assertThat(result.placed()).isTrue();
        assertThat(result.policyRestricted()).isFalse();
        assertThat(result.reasons()).containsExactly("Minimum CGPA required is 9.50; yours is 9.00");
    }

    @Test
    void nobodyAppliesWithoutARoomForOneMoreAcceptance() {
        PlacementPolicy policy = policy(PlacementStart.SELECTION, PlacedStudentRule.ANY_JOB, 2);
        assertThat(check(policy, standing(0, 1, 0, "900000"), "1").eligible()).isTrue();
        assertThat(check(policy, standing(0, 2, 0, "900000"), "1").reasons()).containsExactly(
            "You have accepted 2 offers. The placement policy allows at most 2, so you cannot apply for more jobs");
    }

    @Test
    void onlyTheChosenBatchesApply() {
        PlacementPolicy policy = new PlacementPolicy();
        policy.setGraduationYears(List.of(2028, 2027));
        assertThat(service.check(student("9.00", 2028), job(null, null), policy, PlacementStanding.NONE).eligible()).isTrue();
        assertThat(service.check(student("9.00", 2026), job(null, null), policy, PlacementStanding.NONE).reasons())
            .containsExactly("The placement policy allows only 2027, 2028 graduates to apply now; your graduation year is 2026");
        assertThat(service.check(null, job(null, null), policy, PlacementStanding.NONE).reasons())
            .containsExactly("Complete your student profile to be considered");
    }

    @Test
    void withoutTheRequirementAWaitingProfileIsEnoughButAReturnedOneIsNot() {
        PlacementPolicy policy = new PlacementPolicy();
        policy.setVerificationRequired(false);
        Student student = student("9.00", 2027);
        student.markPending();
        assertThat(service.check(student, job(null, null), policy, PlacementStanding.NONE).eligible()).isTrue();
        student.markRejected(new User(), LocalDateTime.now(), "Wrong CGPA");
        assertThat(service.check(student, job(null, null), policy, PlacementStanding.NONE).eligible()).isFalse();
    }

    private static EligibilityCriterion criterion(EligibilityResponse result, EligibilityRule rule) {
        return result.criteria().stream().filter(criterion -> criterion.rule() == rule).findFirst().orElseThrow();
    }

    /** Uses every rule. completeStudent() is exactly at each limit. */
    private static Job strictJob() {
        Job job = job("8.00", 2027);
        job.setEligibleBranches(List.of(ECE, CSE));
        job.setMinimumTenthPercentage(new BigDecimal("60.00"));
        job.setMinimumPreDegreePercentage(new BigDecimal("65"));
        job.setMaximumActiveBacklogs(0);
        job.setMaximumTotalBacklogs(2);
        job.setRequiredSkills(List.of("Spring Boot", "java"));
        return job;
    }

    private static Student completeStudent() {
        Student student = student("8.0", 2027);
        student.setStandardBranch(CSE);
        student.setTenthPercentage(new BigDecimal("60.0"));
        student.setPreDegree(PreDegreeQualification.PUC, new BigDecimal("65.00"));
        student.setBacklogs(0, 2);
        student.setSkills(List.of("Java", "spring boot", "SQL"));
        return student;
    }

    private EligibilityResponse check(Student student, Job job) {
        return service.check(student, job, new PlacementPolicy(), PlacementStanding.NONE);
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
        job.setGraduationYears(year == null ? List.of() : List.of(year));
        return job;
    }
}
