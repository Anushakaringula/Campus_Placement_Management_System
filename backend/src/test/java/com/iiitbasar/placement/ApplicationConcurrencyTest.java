package com.iiitbasar.placement;

import com.iiitbasar.placement.dto.ApplicationRequest;
import com.iiitbasar.placement.dto.StudentRequest;
import com.iiitbasar.placement.service.ApplicationService;
import com.iiitbasar.placement.service.JobService;
import com.iiitbasar.placement.service.PlacementDriveService;
import com.iiitbasar.placement.service.StudentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Applying, job, drive, profile and application status changes at the same time. */
class ApplicationConcurrencyTest extends ConcurrencyTestSupport {

    @Autowired
    private JobService jobService;

    @Autowired
    private ApplicationService applicationService;

    @Autowired
    private StudentService studentService;

    @Autowired
    private PlacementDriveService driveService;

    private long jobId;
    private long companyUser;
    private long studentUser;

    @BeforeEach
    void openJob() {
        saveProfile("POST", 9.0, 2027);
        jobId = publishedJob(companyA);
        companyUser = userId("a@example.com");
        studentUser = userId("student@example.com");
    }

    @Test
    void simultaneousDuplicateRequestsCreateOneApplication() throws Exception {
        List<Integer> statuses = race(8, i -> () -> apply().status());

        assertThat(statuses).containsOnlyOnce(201);
        assertThat(statuses.stream().filter(status -> status == 409)).hasSize(7);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM applications", Integer.class)).isEqualTo(1);
    }

    @Test
    void heldInsertMakesTheDuplicateHitTheUniqueConstraint() throws Exception {
        // The first insert is not committed, so the second request passes the exists check.
        Reply second = whileHolding(
            () -> applicationService.apply(studentUser, jobId, new ApplicationRequest(null, null)),
            this::apply);

        assertThat(second.status()).isEqualTo(409);
        assertThat(second.text("message")).isEqualTo("You have already applied for this job");
    }

    @Test
    void applyWaitsForACloseInProgressAndIsThenRefused() throws Exception {
        Reply apply = whileHolding(
            () -> jobService.closeJob(companyUser, jobId),
            this::apply);

        assertThat(apply.status()).isEqualTo(409);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM applications", Integer.class)).isZero();
    }

    @Test
    void closeWaitsForAnApplicationInProgressAndBothSucceed() throws Exception {
        Reply close = whileHolding(
            () -> applicationService.apply(studentUser, jobId, new ApplicationRequest(null, null)),
            () -> call("PATCH", "/company/jobs/" + jobId + "/close", companyA, null));

        assertThat(close.text("status")).isEqualTo("CLOSED");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM applications", Integer.class)).isEqualTo(1);
    }

    @Test
    void applyWaitsForAProfileReturnInProgressAndIsThenRefused() {
        long studentId = jdbc.queryForObject("SELECT id FROM students WHERE user_id = ?", Long.class, studentUser);

        Reply apply = whileHolding(
            () -> studentService.reject(userId("tpo@example.com"), studentId, "Check CGPA"),
            this::apply);

        assertThat(apply.status()).isEqualTo(422);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM applications", Integer.class)).isZero();
    }

    @Test
    void verifyingWaitsForAProfileEditInProgressAndIsThenRefused() {
        Map<String, Object> seenByTpo = profile("B200001", 9.0, 2027);
        long studentId = jdbc.queryForObject("SELECT id FROM students WHERE user_id = ?", Long.class, studentUser);
        jdbc.update("UPDATE students SET verification_status = 'PENDING', reviewed_at = NULL, reviewed_by = NULL");

        Reply verify = whileHolding(
            () -> studentService.updateProfile(studentUser,
                request("9.9", null)),
            () -> call("PATCH", "/tpo/students/" + studentId + "/verify", tpo, seenByTpo));

        assertThat(verify.status()).isEqualTo(409);
        assertThat(jdbc.queryForObject("SELECT verification_status FROM students", String.class)).isEqualTo("PENDING");
    }

    @Test
    void applyWaitsWhileAVerifiedStudentAddsDetailsAndIsThenRefused() {
        Reply apply = whileHolding(
            () -> studentService.updateProfile(studentUser, request("9.0", new BigDecimal("91.5"))),
            this::apply);

        assertThat(apply.status()).isEqualTo(422);
        assertThat(apply.text("message")).contains("waiting for verification");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM applications", Integer.class)).isZero();
    }

    @Test
    void applyUsesTheSkillsThatRemainAfterAnEditInProgress() {
        studentService.updateSkills(studentUser, List.of("Java"));
        jdbc.update("INSERT INTO job_required_skills (job_id, skill) VALUES (?, 'java')", jobId);

        Reply apply = whileHolding(
            () -> studentService.updateSkills(studentUser, List.of("Python")),
            this::apply);

        assertThat(apply.status()).isEqualTo(422);
        assertThat(apply.text("message")).contains("Required skills not in your profile: java");
    }

    @Test
    void applyWaitsForASelectionInProgressAndIsThenRefused() {
        long id = apply().body().get("id").asLong();
        jdbc.update("UPDATE applications SET status = 'SHORTLISTED'");
        long next = publishedJob(companyB);

        Reply second = whileHolding(
            () -> applicationService.select(companyUser, id),
            () -> call("POST", "/jobs/" + next + "/apply", student, null));

        assertThat(second.status()).isEqualTo(422);
        assertThat(second.text("message")).contains("already placed");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM applications", Integer.class)).isEqualTo(1);
    }

    // ---------- Placement drives ----------

    @Test
    void applyWaitsForADriveCancellationInProgressAndIsThenRefused() {
        long driveId = putJobInDrive();

        Reply apply = whileHolding(() -> driveService.cancelDrive(userId("tpo@example.com"), driveId), this::apply);

        assertThat(apply.status()).isEqualTo(409);
        assertThat(apply.text("message")).contains("was cancelled");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM applications", Integer.class)).isZero();
    }

    @Test
    void cancellationWaitsForAnApplicationInProgressAndKeepsIt() {
        long driveId = putJobInDrive();

        Reply cancel = whileHolding(
            () -> applicationService.apply(studentUser, jobId, new ApplicationRequest(null, null)),
            () -> call("PATCH", "/tpo/drives/" + driveId + "/cancel", tpo, null));

        assertThat(cancel.text("status")).isEqualTo("CANCELLED");
        assertThat(call("GET", "/students/me/applications", student, null).body().get(0).get("status").asString())
            .isEqualTo("APPLIED");
    }

    @Test
    void publishingWaitsForADriveCancellationInProgressAndIsThenRefused() {
        long driveId = putJobInDrive();
        jdbc.update("UPDATE jobs SET status = 'DRAFT' WHERE id = ?", jobId);

        Reply publish = whileHolding(
            () -> driveService.cancelDrive(userId("tpo@example.com"), driveId),
            () -> call("PATCH", "/company/jobs/" + jobId + "/publish", companyA, null));

        assertThat(publish.status()).isEqualTo(400);
        assertThat(jdbc.queryForObject("SELECT status FROM jobs WHERE id = ?", String.class, jobId)).isEqualTo("DRAFT");
    }

    @Test
    void studentsApplyingInTheSameDriveDoNotBlockEachOther() {
        putJobInDrive();
        String other = eligibleStudent("other");

        inTransaction(() -> {
            applicationService.apply(studentUser, jobId, new ApplicationRequest(null, null));
            Future<Reply> second = threads.submit(() -> call("POST", "/jobs/" + jobId + "/apply", other, null));
            assertThat(get(second).status()).as("finishes while the first is still open").isEqualTo(201);
        });
    }

    /** All four locks at once. A wrong lock order would show up as a 500 from a deadlock. */
    @Test
    void applyCloseCancelAndProfileReturnNeverDeadlock() throws Exception {
        long studentId = jdbc.queryForObject("SELECT id FROM students WHERE user_id = ?", Long.class, studentUser);
        long driveId = putJobInDrive();

        for (int round = 0; round < 15; round++) {
            jdbc.update("DELETE FROM applications");
            jdbc.update("UPDATE jobs SET status = 'PUBLISHED'");
            jdbc.update("UPDATE placement_drives SET status = 'SCHEDULED'");
            saveProfile("PUT", 9.0, 2027);

            List<Integer> statuses = race(4, i -> () -> switch (i) {
                case 0 -> apply().status();
                case 1 -> call("PATCH", "/company/jobs/" + jobId + "/close", companyA, null).status();
                case 2 -> call("PATCH", "/tpo/drives/" + driveId + "/cancel", tpo, null).status();
                default -> call("PATCH", "/tpo/students/" + studentId + "/reject", tpo, Map.of("reason", "Check")).status();
            });

            assertThat(statuses.get(0)).isIn(201, 409, 422);
            assertThat(statuses.subList(1, 4)).containsOnly(200);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM applications", Integer.class))
                .isEqualTo(statuses.get(0) == 201 ? 1 : 0);
        }
    }

    @Test
    void differentStudentsDoNotBlockEachOther() {
        String other = eligibleStudent("other");

        inTransaction(() -> {
            applicationService.apply(studentUser, jobId, new ApplicationRequest(null, null));
            Future<Reply> second = threads.submit(() -> call("POST", "/jobs/" + jobId + "/apply", other, null));
            assertThat(get(second).status()).as("finishes while the first is still open").isEqualTo(201);
        });
    }

    @Test
    void shortlistWaitsForAWithdrawalAndIsThenRefused() throws Exception {
        long id = apply().body().get("id").asLong();

        Reply shortlist = whileHolding(
            () -> applicationService.withdraw(studentUser, id),
            () -> call("PATCH", "/company/applications/" + id + "/shortlist", companyA, null));

        assertThat(shortlist.status()).isEqualTo(409);
        assertThat(statusOf(id)).isEqualTo("WITHDRAWN");
    }

    @Test
    void conflictingFinalDecisionsHaveExactlyOneWinner() throws Exception {
        long id = apply().body().get("id").asLong();
        String company = "/company/applications/" + id;
        String[][] requests = {
            {company + "/select", companyA, "SELECTED"},
            {company + "/reject", companyA, "REJECTED"},
            {"/students/me/applications/" + id + "/withdraw", student, "WITHDRAWN"},
        };

        for (int round = 0; round < 10; round++) {
            jdbc.update("UPDATE applications SET status = 'SHORTLISTED' WHERE id = ?", id);

            List<Integer> statuses = race(3, i -> () -> call("PATCH", requests[i][0], requests[i][1],
                Map.of("reason", "Not a match")).status());

            assertThat(statuses).containsOnlyOnce(200);
            assertThat(statuses.stream().filter(status -> status == 409)).hasSize(2);
            assertThat(statusOf(id)).isEqualTo(requests[statuses.indexOf(200)][2]);
        }
    }

    @Test
    void otherDatabaseErrorsAreNotReportedAsDuplicates() {
        // Calling the service directly skips @Valid, so the database rejects the long link.
        assertThatThrownBy(() -> applicationService.apply(studentUser, jobId, new ApplicationRequest(null, "x".repeat(256))))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    // ---------- Helpers ----------

    private long putJobInDrive() {
        long driveId = createDrive("Company A");
        jdbc.update("UPDATE jobs SET drive_id = ? WHERE id = ?", driveId, jobId);
        return driveId;
    }

    private Reply apply() {
        return call("POST", "/jobs/" + jobId + "/apply", student, null);
    }

    private String statusOf(long id) {
        return jdbc.queryForObject("SELECT status FROM applications WHERE id = ?", String.class, id);
    }

    private static StudentRequest request(String cgpa, BigDecimal tenthPercentage) {
        return new StudentRequest("B200001", "CSE", 2027, new BigDecimal(cgpa),
            null, tenthPercentage, null, null, null, null, null);
    }
}
