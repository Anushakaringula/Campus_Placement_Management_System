package com.iiitbasar.placement;

import com.iiitbasar.placement.enums.*;
import com.iiitbasar.placement.exception.DatabaseErrors;
import com.iiitbasar.placement.exception.GlobalExceptionHandler;
import com.iiitbasar.placement.repository.JobRepository;
import com.iiitbasar.placement.repository.StudentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/** The rules of the database say the same as the Java enums and the request classes. */
class SchemaRulesApiTest extends ApiTestSupport {

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private GlobalExceptionHandler errors;

    @Autowired
    private PlatformTransactionManager transactions;

    /** Whoever adds a value to one of these enums learns here that it needs a migration. */
    @Test
    void theListsOfTheDatabaseAreTheJavaEnums() {
        Map<String, Class<? extends Enum<?>>> lists = Map.ofEntries(
            Map.entry("chk_user_role", Role.class),
            Map.entry("chk_audit_role", Role.class),
            Map.entry("chk_application_status", ApplicationStatus.class),
            Map.entry("chk_job_status", JobStatus.class),
            Map.entry("chk_interview_status", InterviewStatus.class),
            Map.entry("chk_interview_mode", InterviewMode.class),
            Map.entry("chk_drive_status", DriveStatus.class),
            Map.entry("chk_drive_mode", DriveMode.class),
            Map.entry("chk_booking_mode", DriveMode.class),
            Map.entry("chk_booking_status", BookingStatus.class),
            Map.entry("chk_slot_status", SlotStatus.class),
            Map.entry("chk_round_type", RoundType.class),
            Map.entry("chk_round_mode", InterviewMode.class),
            Map.entry("chk_round_status", RoundStatus.class),
            Map.entry("chk_result_status", RoundResultStatus.class),
            Map.entry("chk_offer_status", OfferStatus.class),
            Map.entry("chk_offer_type", EmploymentType.class),
            Map.entry("chk_student_degree", Degree.class),
            Map.entry("chk_student_pre_degree", PreDegreeQualification.class),
            Map.entry("chk_student_verification_status", VerificationStatus.class),
            Map.entry("chk_policy_start", PlacementStart.class),
            Map.entry("chk_policy_placed", PlacedStudentRule.class));

        lists.forEach((constraint, type) -> {
            String rule = jdbc.queryForObject(
                "SELECT pg_get_constraintdef(oid) FROM pg_constraint WHERE conname = ?", String.class, constraint);
            Set<String> values = Pattern.compile("'([A-Z_]+)'").matcher(rule).results()
                .map(match -> match.group(1)).collect(Collectors.toSet());

            assertThat(values).as(constraint).isEqualTo(
                Arrays.stream(type.getEnumConstants()).map(Enum::name).collect(Collectors.toSet()));
        });
    }

    @Test
    void theDatabaseRefusesValuesOutsideOfTheRules() {
        saveProfile("POST", 9.0, 2027);
        long job = publishedJob(companyA);
        createDrive("Company A");
        long application = call("POST", "/jobs/" + job + "/apply", student, Map.of()).body().get("id").asLong();
        jdbc.update("INSERT INTO interviews (application_id, round_name, scheduled_at, mode) "
            + "VALUES (?, 'HR', now(), 'ONLINE')", application);
        jdbc.update("INSERT INTO recruitment_rounds (job_id, sequence_number, type, name, mandatory, status) "
            + "VALUES (?, 1, 'CUSTOM', 'Test', true, 'PLANNED')", job);

        Map<String, String> refused = Map.ofEntries(
            Map.entry("UPDATE users SET role = 'ADMIN'", "chk_user_role"),
            Map.entry("UPDATE applications SET status = 'applied'", "chk_application_status"),
            Map.entry("UPDATE applications SET status = NULL", "not-null"),
            Map.entry("UPDATE jobs SET status = 'EXPIRED'", "chk_job_status"),
            Map.entry("UPDATE jobs SET status = NULL", "not-null"),
            Map.entry("UPDATE jobs SET minimum_cgpa = 10.01", "chk_job_cgpa"),
            Map.entry("UPDATE jobs SET salary = -0.01", "chk_job_salary"),
            Map.entry("UPDATE interviews SET status = 'DONE'", "chk_interview_status"),
            Map.entry("UPDATE interviews SET status = NULL", "not-null"),
            Map.entry("UPDATE interviews SET mode = 'HYBRID'", "chk_interview_mode"),
            Map.entry("UPDATE placement_drives SET status = 'OPEN'", "chk_drive_status"),
            Map.entry("UPDATE placement_drives SET status = NULL", "not-null"),
            Map.entry("UPDATE placement_drives SET mode = ''", "chk_drive_mode"),
            Map.entry("UPDATE recruitment_rounds SET type = 'OTHER'", "chk_round_type"),
            Map.entry("UPDATE recruitment_rounds SET mode = 'HYBRID'", "chk_round_mode"),
            Map.entry("UPDATE students SET cgpa = 10.01", "chk_student_cgpa"),
            Map.entry("UPDATE students SET cgpa = -0.01", "chk_student_cgpa"),
            Map.entry("UPDATE students SET graduation_year = 1999", "chk_student_year"),
            Map.entry("UPDATE job_graduation_years SET graduation_year = 2101", "chk_job_year"),
            Map.entry("INSERT INTO placement_policy_years VALUES (1, 1999)", "chk_policy_year"));

        refused.forEach((sql, rule) ->
            assertThatThrownBy(() -> jdbc.update(sql)).as(sql)
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining(rule));

        for (String accepted : List.of("UPDATE students SET cgpa = 10, graduation_year = 2100",
                "UPDATE students SET cgpa = 0, graduation_year = 2000",
                "UPDATE jobs SET minimum_cgpa = 10, salary = 0", "UPDATE jobs SET minimum_cgpa = NULL, salary = NULL")) {
            assertThat(jdbc.update(accepted)).as(accepted).isPositive();
        }
    }

    /** A new foreign key needs an index or a place on this list. */
    @Test
    void everyForeignKeyHasAnIndexOrAReason() {
        List<String> without = jdbc.queryForList("""
            SELECT c.conrelid::regclass || '.' || a.attname
            FROM pg_constraint c JOIN pg_attribute a ON a.attrelid = c.conrelid AND a.attnum = c.conkey[1]
            WHERE c.contype = 'f' AND NOT EXISTS (
                SELECT 1 FROM pg_index i WHERE i.indrelid = c.conrelid AND i.indkey[0] = c.conkey[1])""", String.class);

        assertThat(without).containsExactlyInAnyOrder(
            // Few rows, so PostgreSQL reads the table anyway.
            "placement_drives.company_id",
            // Branches and users are never deleted, and nobody searches by these columns.
            "job_eligible_branches.branch_code", "students.branch_code", "students.reviewed_by",
            "drive_booking_requests.reviewed_by", "applications.rejected_by",
            "drive_slots.created_by", "placement_policies.updated_by");
    }

    /** The API refuses the same values first, and names the field. */
    @Test
    void theRequestLimitsAreTheSame() {
        for (Object[] limit : new Object[][] {{10.0, 2100, 201}, {10.01, 2100, 400}, {-0.01, 2027, 400}, {9.0, 2101, 400}}) {
            jdbc.update("DELETE FROM students");
            assertThat(call("POST", "/students/me", student, profile("B200001", (double) limit[0], (int) limit[1])).status())
                .as(Arrays.toString(limit)).isEqualTo(limit[2]);
        }
    }

    /** If a check in Java were missing, the user would still get a useful answer. */
    @Test
    void aValueRefusedByTheDatabaseIsNotAnUnexpectedError() {
        saveProfile("POST", 9.0, 2027);

        DataIntegrityViolationException value = refusedChange(() -> {
            var saved = studentRepository.findAll().getFirst();
            saved.setCgpa(new BigDecimal("11"));
            studentRepository.saveAndFlush(saved);
        });
        assertThat(DatabaseErrors.isRefusedValue(value)).isTrue();
        assertThat(errors.handleDataIntegrity(value).getStatusCode().value()).isEqualTo(400);

        long job = publishedJob(companyA);
        call("POST", "/jobs/" + job + "/apply", student, Map.of());
        jdbc.update("DELETE FROM job_graduation_years");
        DataIntegrityViolationException reference = refusedChange(() -> {
            jobRepository.deleteById(job);
            jobRepository.flush();
        });
        assertThat(errors.handleDataIntegrity(reference).getStatusCode().value()).isEqualTo(409);

        assertThat(errors.handleLockFailure(new CannotAcquireLockException("deadlock detected")).getStatusCode().value())
            .isEqualTo(409);
    }

    private DataIntegrityViolationException refusedChange(Runnable change) {
        return catchThrowableOfType(DataIntegrityViolationException.class, () ->
            new TransactionTemplate(transactions).executeWithoutResult(status -> change.run()));
    }
}
