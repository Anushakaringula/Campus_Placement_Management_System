package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.EligibilityCriterion;
import com.iiitbasar.placement.dto.EligibilityResponse;
import com.iiitbasar.placement.dto.PlacementStanding;
import com.iiitbasar.placement.entity.Branch;
import com.iiitbasar.placement.entity.Job;
import com.iiitbasar.placement.entity.PlacementDrive;
import com.iiitbasar.placement.entity.PlacementPolicy;
import com.iiitbasar.placement.entity.Student;
import com.iiitbasar.placement.enums.EligibilityRule;
import com.iiitbasar.placement.enums.JobStatus;
import com.iiitbasar.placement.enums.PlacedStudentRule;
import com.iiitbasar.placement.enums.PlacementStart;
import com.iiitbasar.placement.enums.VerificationStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.iiitbasar.placement.service.DisplayTime.DATE;

/**
 * The only place that decides whether a student may apply for a job: the placement policy, the
 * profile's verification and the job's own rules.
 * ApplicationService calls check() again when a student applies, so an
 * eligibility value shown earlier in the browser is never trusted.
 */
@Service
public class EligibilityService {

    private static final String ALREADY_PLACED = "You are already placed through campus placement";

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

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
     * @param standing the student's selections and offers. The policy decides what they mean
     */
    public EligibilityResponse check(
            Student student, Job job, PlacementPolicy policy, PlacementStanding standing) {

        Breakdown breakdown = new Breakdown();

        // A drive problem is more useful to the student than the general message.
        if (!isOpen(job)) {
            breakdown.reasons.add(driveProblem(job)
                    .orElse("This job is not open for applications"));
        }

        Breakdown policyBreakdown = new Breakdown();
        checkPlacement(policyBreakdown, job, policy, standing);
        checkBatch(policyBreakdown, student, policy);
        breakdown.addAll(policyBreakdown);

        checkVerification(breakdown, student, policy);
        checkRules(breakdown, student == null ? new Student() : student, job);

        // cgpa is nullable in the database, so an existing row can still be incomplete.
        boolean profileComplete =
                student != null && student.getCgpa() != null;

        boolean verified = profileComplete
                && student.getVerificationStatus() == VerificationStatus.VERIFIED;

        List<String> reasons = breakdown.reasons;

        boolean policyRestricted = profileComplete && !policyBreakdown.reasons.isEmpty();

        // Without a profile, or if the policy refuses, no other reason matters. The criteria still show everything.
        if (!profileComplete) {
            reasons = new ArrayList<>();
            if (!isOpen(job)) {
                reasons.add(breakdown.reasons.getFirst());
            }
            reasons.add("Complete your student profile to be considered");
        } else if (policyRestricted) {
            reasons = policyBreakdown.reasons;
        }

        return new EligibilityResponse(
            reasons.isEmpty(), profileComplete, verified,
            profileComplete && policy.isPlaced(standing), policyRestricted, reasons, breakdown.criteria
        );
    }

    /** Nothing to check for a student whom no company has selected. */
    private void checkPlacement(
            Breakdown breakdown, Job job, PlacementPolicy policy, PlacementStanding standing) {

        if (standing.selections() == 0) {
            return;
        }

        boolean placed = policy.isPlaced(standing);
        boolean fromAcceptance = policy.getPlacementStartsAt() == PlacementStart.OFFER_ACCEPTANCE;
        PlacedStudentRule rule = policy.getPlacedStudents();

        breakdown.add(EligibilityRule.CAMPUS_SELECTION,
                switch (rule) {
                    case NO_JOBS -> fromAcceptance ? "No accepted offer yet" : "Not selected by a company yet";
                    case DREAM_JOBS -> "Placed students can apply for dream jobs";
                    case ANY_JOB -> "Placed students can apply";
                },
                describe(standing),
                !placed || rule != PlacedStudentRule.NO_JOBS,
                fromAcceptance
                    ? "You accepted an offer. " + ALREADY_PLACED + ", so you cannot apply for more jobs"
                    : ALREADY_PLACED + ", so you cannot apply for more jobs");

        if (placed && rule == PlacedStudentRule.NO_JOBS) {
            return;
        }

        if (policy.getMaximumAcceptedOffers() != null && standing.accepted() > 0) {
            breakdown.add(EligibilityRule.ACCEPTED_OFFERS,
                    "Fewer than " + policy.getMaximumAcceptedOffers(), text(standing.accepted()),
                    !policy.isAcceptanceLimitReached(standing),
                    "You have accepted " + TextUtils.count(standing.accepted(), "offer")
                        + ". The placement policy allows at most " + policy.getMaximumAcceptedOffers()
                        + ", so you cannot apply for more jobs");
        }

        if (placed && rule == PlacedStudentRule.DREAM_JOBS) {
            checkDream(breakdown, job, policy, standing);
        }
    }

    /** "Selected by 2 companies. Offers: 1 waiting, 1 declined" */
    private static String describe(PlacementStanding standing) {

        String offers = Stream.of(
                    number(standing.pending(), "waiting"), number(standing.accepted(), "accepted"),
                    number(standing.declined(), "declined"), number(standing.expired(), "expired"),
                    number(standing.revoked(), "revoked"))
                .filter(Objects::nonNull)
                .collect(Collectors.joining(", "));

        return "Selected by " + (standing.selections() == 1 ? "1 company" : standing.selections() + " companies")
                + (offers.isEmpty() ? ", no offer yet" : ". Offers: " + offers);
    }

    private static String number(long count, String state) {
        return count == 0 ? null : count + " " + state;
    }

    /** The advertised salary of the job counts, because there is no offer yet. */
    private void checkDream(
            Breakdown breakdown, Job job, PlacementPolicy policy, PlacementStanding standing) {

        String start = ALREADY_PLACED + ", so you can apply only for dream jobs. ";
        BigDecimal salary = job.getSalary();
        String actual = salary == null ? null : TextUtils.rupees(salary);
        String pays = salary == null ? "This job does not state its salary" : "This job pays " + actual;

        if (policy.getDreamMinimumSalary() != null) {
            String minimum = TextUtils.rupees(policy.getDreamMinimumSalary());

            breakdown.add(EligibilityRule.DREAM_SALARY, "At least " + minimum, actual,
                    salary != null && salary.compareTo(policy.getDreamMinimumSalary()) >= 0,
                    start + "Dream jobs pay at least " + minimum + " per year. " + pays);
        }

        // Only with restrictions from the acceptance on, so a placed student always has an accepted package.
        if (policy.getDreamMinimumIncrease() != null) {
            BigDecimal minimum = standing.bestAccepted()
                    .multiply(policy.getDreamMinimumIncrease().add(HUNDRED))
                    .divide(HUNDRED, 2, RoundingMode.CEILING);
            String percent = policy.getDreamMinimumIncrease().stripTrailingZeros().toPlainString() + "%";

            breakdown.add(EligibilityRule.DREAM_INCREASE,
                    "At least " + TextUtils.rupees(minimum) + " (" + percent + " more than you accepted)", actual,
                    salary != null && salary.compareTo(minimum) >= 0,
                    (breakdown.reasons.isEmpty() ? start : "")
                        + "Dream jobs pay at least " + percent + " more than your accepted package of "
                        + TextUtils.rupees(standing.bestAccepted()) + ", which is " + TextUtils.rupees(minimum)
                        + ". " + pays);
        }
    }

    private void checkBatch(Breakdown breakdown, Student student, PlacementPolicy policy) {

        if (policy.getGraduationYears().isEmpty()) {
            return;
        }

        Integer year = student == null ? null : student.getGraduationYear();
        String years = join(policy.getGraduationYears().stream().sorted());

        breakdown.add(EligibilityRule.PLACEMENT_BATCH, years, text(year), policy.includesBatch(year),
                "The placement policy allows only " + years + " graduates to apply now; your graduation year is " + year);
    }

    private void checkVerification(Breakdown breakdown, Student student, PlacementPolicy policy) {

        VerificationStatus status =
                student == null ? null : student.getVerificationStatus();

        String actual = switch (status) {
            case null -> null;
            case PENDING -> "Waiting for review";
            case VERIFIED -> "Verified";
            case REJECTED -> "Returned for correction";
        };

        // Without the requirement a waiting profile is enough. A returned one has a known mistake.
        boolean required = policy.isVerificationRequired();

        breakdown.add(EligibilityRule.VERIFICATION,
                required ? "Verified" : "Not returned for correction", actual,
                status == VerificationStatus.VERIFIED
                    || (!required && status == VerificationStatus.PENDING),
                status == VerificationStatus.REJECTED
                    ? "The placement office returned your profile. Correct it and submit it again"
                    : "Your profile is waiting for verification by the placement office");
    }

    /** Only the rules that the company set. A missing value fails only the rule that needs it. */
    private void checkRules(Breakdown breakdown, Student student, Job job) {

        if (job.getMinimumCgpa() != null) {
            checkMinimum(breakdown, EligibilityRule.CGPA,
                    job.getMinimumCgpa(), student.getCgpa(), "", "CGPA");
        }

        if (!job.getGraduationYears().isEmpty()) {
            String years = join(job.getGraduationYears().stream().sorted());

            breakdown.add(EligibilityRule.GRADUATION_YEAR, years,
                    text(student.getGraduationYear()),
                    job.getGraduationYears().contains(student.getGraduationYear()),
                    "Open to " + years + " graduates only; your graduation year is "
                        + student.getGraduationYear());
        }

        if (!job.getEligibleBranches().isEmpty()) {
            checkBranch(breakdown, student, job);
        }

        if (job.getMinimumTenthPercentage() != null) {
            checkMinimum(breakdown, EligibilityRule.TENTH_PERCENTAGE,
                    job.getMinimumTenthPercentage(), student.getTenthPercentage(),
                    "%", "10th percentage");
        }

        if (job.getMinimumPreDegreePercentage() != null) {
            checkMinimum(breakdown, EligibilityRule.PRE_DEGREE_PERCENTAGE,
                    job.getMinimumPreDegreePercentage(), student.getPreDegreePercentage(),
                    "%", student.getPreDegreeQualification() == null
                        ? "12th, PUC or Diploma percentage"
                        : student.getPreDegreeQualification().label() + " percentage");
        }

        if (job.getMaximumActiveBacklogs() != null) {
            checkMaximum(breakdown, EligibilityRule.ACTIVE_BACKLOGS,
                    job.getMaximumActiveBacklogs(), student.getActiveBacklogs(), "active backlogs");
        }

        if (job.getMaximumTotalBacklogs() != null) {
            checkMaximum(breakdown, EligibilityRule.TOTAL_BACKLOGS,
                    job.getMaximumTotalBacklogs(), student.getTotalBacklogs(), "total backlogs");
        }

        if (!job.getRequiredSkills().isEmpty()) {
            checkSkills(breakdown, student, job);
        }
    }

    private void checkMinimum(
            Breakdown breakdown,
            EligibilityRule rule,
            BigDecimal minimum,
            BigDecimal actual,
            String unit,
            String name) {

        String required = minimum.toPlainString() + unit;

        // compareTo ignores scale: 8.0 and 8.00 are the same mark, but equals() says they differ.
        breakdown.add(rule, "At least " + required,
                actual == null ? null : actual.toPlainString() + unit,
                actual != null && actual.compareTo(minimum) >= 0,
                actual == null
                    ? "This job needs your " + name + ". Add it to your profile"
                    : "Minimum " + name + " required is " + required
                        + "; yours is " + actual.toPlainString() + unit);
    }

    private void checkMaximum(
            Breakdown breakdown,
            EligibilityRule rule,
            int maximum,
            Integer actual,
            String name) {

        breakdown.add(rule, maximum == 0 ? "None" : "At most " + maximum,
                text(actual),
                actual != null && actual <= maximum,
                actual == null
                    ? "This job needs your number of " + name + ". Add it to your profile"
                    : "At most " + maximum + " " + name + " allowed; you have " + actual);
    }

    private void checkBranch(Breakdown breakdown, Student student, Job job) {

        String branches = join(job.getEligibleBranches().stream().map(Branch::getCode).sorted());
        Branch branch = student.getStandardBranch();

        boolean passed = branch != null && job.getEligibleBranches().stream()
                .anyMatch(eligible -> eligible.getCode().equals(branch.getCode()));

        breakdown.add(EligibilityRule.BRANCH, branches, student.getBranch(), passed,
                branch == null
                    ? "Open to " + branches + " only; choose your branch from the list in your profile"
                    : "Open to " + branches + " only; your branch is " + branch.getCode());
    }

    /** All required skills are needed. Capital letters do not matter. */
    private void checkSkills(Breakdown breakdown, Student student, Job job) {

        Set<String> own = student.getSkills().stream()
                .map(TextUtils::skillKey)
                .collect(Collectors.toSet());

        Map<Boolean, List<String>> byMatch = job.getRequiredSkills().stream()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .collect(Collectors.partitioningBy(skill -> own.contains(TextUtils.skillKey(skill))));

        List<String> matched = byMatch.get(true);
        List<String> missing = byMatch.get(false);

        String actual = own.isEmpty() ? null
                : matched.isEmpty() ? "None of these"
                : String.join(", ", matched);

        breakdown.add(EligibilityRule.SKILLS,
                join(job.getRequiredSkills().stream().sorted(String.CASE_INSENSITIVE_ORDER)),
                actual, missing.isEmpty(),
                "Required skills not in your profile: " + String.join(", ", missing));
    }

    private static String text(Object value) {
        return value == null ? null : value.toString();
    }

    private static String join(Stream<?> values) {
        return values.map(Object::toString).collect(Collectors.joining(", "));
    }

    /** Collects every rule for the breakdown, and a sentence for each rule that failed. */
    private static class Breakdown {

        private final List<EligibilityCriterion> criteria = new ArrayList<>();
        private final List<String> reasons = new ArrayList<>();

        void addAll(Breakdown other) {
            criteria.addAll(other.criteria);
            reasons.addAll(other.reasons);
        }

        void add(EligibilityRule rule, String required, String actual, boolean passed, String reason) {

            criteria.add(new EligibilityCriterion(rule, rule.label(), required, actual, passed));

            if (!passed) {
                reasons.add(reason);
            }
        }
    }
}
