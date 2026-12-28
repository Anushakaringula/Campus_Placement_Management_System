package com.iiitbasar.placement;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Applying, tracking, selecting candidates, TPO monitoring and dashboard counts. */
class ApplicationApiTest extends ApiTestSupport {

    private static final Map<String, Object> REASON = Map.of("reason", "Not a match");

    // ---------- Student ----------

    @Test
    void eligibleStudentAppliesOnceAndCanTrackTheApplication() {
        saveProfile("POST", 8.0, 2027);
        long jobId = publishedJob(companyA);
        assertThat(call("GET", "/jobs/" + jobId, student, null).body().get("applicationStatus").isNull()).isTrue();

        // Identity, status and eligibility sent by the client must be ignored.
        Reply applied = call("POST", "/jobs/" + jobId + "/apply", student, Map.of(
            "resumeUrl", "https://example.com/cv.pdf", "studentId", 999, "status", "SELECTED", "eligible", true));

        assertThat(applied.status()).isEqualTo(201);
        assertThat(applied.text("status")).isEqualTo("APPLIED");
        assertThat(applied.text("jobTitle")).isEqualTo("Software Engineer");
        assertThat(applied.text("companyName")).isEqualTo("Company A");
        assertThat(applied.text("resumeUrl")).isEqualTo("https://example.com/cv.pdf");
        assertThat(applied.body().get("appliedAt").isNull()).isFalse();

        Reply again = call("POST", "/jobs/" + jobId + "/apply", student, null);
        assertThat(again.status()).isEqualTo(409);
        assertThat(again.text("message")).contains("already applied");

        assertThat(call("GET", "/jobs/" + jobId, student, null).text("applicationStatus")).isEqualTo("APPLIED");
        JsonNode listed = call("GET", "/jobs", student, null).body().get(0);
        assertThat(listed.get("applicationId").asLong()).isEqualTo(applied.body().get("id").asLong());

        // Still visible to the student after the job closes.
        call("PATCH", "/company/jobs/" + jobId + "/close", companyA, null);
        assertThat(call("GET", "/students/me/applications", student, null).body().size()).isEqualTo(1);
    }

    @Test
    void applyingIsRefusedWithoutAProfileOrEligibility() {
        long jobId = publishedJob(companyA);
        String path = "/jobs/" + jobId + "/apply";

        Reply noProfile = call("POST", path, student, null);
        assertThat(noProfile.status()).isEqualTo(422);
        assertThat(noProfile.text("message")).contains("Complete your student profile");

        saveProfile("POST", 7.99, 2026);
        Reply ineligible = call("POST", path, student, Map.of("eligible", true));
        assertThat(ineligible.status()).isEqualTo(422);
        assertThat(ineligible.text("message")).contains("Minimum CGPA required is 8.00", "2027 graduates only");

        assertThat(applicationCount()).isZero();
    }

    @Test
    void applyingIsRefusedWhenTheJobIsNotOpen() {
        saveProfile("POST", 9.0, 2027);

        long draft = createJob(companyA, job(TODAY.plusDays(5)));
        assertThat(apply(student, draft).status()).as("draft stays hidden").isEqualTo(404);
        assertThat(apply(student, 999999).status()).isEqualTo(404);

        long closed = publishedJob(companyA);
        call("PATCH", "/company/jobs/" + closed + "/close", companyA, null);
        assertThat(apply(student, closed).status()).isEqualTo(409);

        long expired = publishedJob(companyA);
        jdbc.update("UPDATE jobs SET application_deadline = ? WHERE id = ?", TODAY.minusDays(1), expired);
        assertThat(apply(student, expired).status()).isEqualTo(409);

        assertThat(applicationCount()).isZero();
    }

    @Test
    void resumeLinkMustBeAWebAddress() {
        saveProfile("POST", 9.0, 2027);
        String path = "/jobs/" + publishedJob(companyA) + "/apply";

        for (String link : List.of("javascript:alert(1)", "ftp://example.com/cv", "https://", "cv.pdf",
                "https://example.com/" + "x".repeat(255))) {
            Reply reply = call("POST", path, student, Map.of("resumeUrl", link));
            assertThat(reply.status()).as(link).isEqualTo(400);
            assertThat(reply.body().get("errors").has("resumeUrl")).isTrue();
        }
        assertThat(applicationCount()).isZero();
    }

    @Test
    void studentWithdrawsOnceAndCannotApplyAgain() {
        saveProfile("POST", 9.0, 2027);
        long jobId = publishedJob(companyA);
        String path = "/students/me/applications/" + applyOk(student, jobId);

        assertThat(call("PATCH", path + "/withdraw", student, null).text("status")).isEqualTo("WITHDRAWN");
        assertThat(call("PATCH", path + "/withdraw", student, null).status()).isEqualTo(409);
        assertThat(apply(student, jobId).status()).isEqualTo(409);
    }

    @Test
    void studentCannotSeeOrWithdrawAnotherStudentsApplication() {
        saveProfile("POST", 9.0, 2027);
        String path = "/students/me/applications/" + applyOk(student, publishedJob(companyA));
        String other = eligibleStudent("other");

        assertThat(call("GET", path, student, null).status()).isEqualTo(200);
        assertThat(call("GET", path, other, null).status()).isEqualTo(404);
        assertThat(call("PATCH", path + "/withdraw", other, null).status()).isEqualTo(404);
        assertThat(call("GET", "/students/me/applications", other, null).body().size()).isZero();
    }

    @Test
    void aPlacedStudentCannotApplyForAnyOtherJob() {
        saveProfile("POST", 9.0, 2027);
        String other = eligibleStudent("other");
        long jobId = publishedJob(companyA);
        long standalone = publishedJob(companyB);
        Map<String, Object> request = job(TODAY.plusDays(5));
        long driveId = createDrive("Company B");
        request.put("driveId", driveId);
        long inDrive = createJob(companyB, request);
        call("PATCH", "/company/jobs/" + inDrive + "/publish", companyB, null);
        select(companyA, applyOk(student, jobId));

        for (long next : new long[] {standalone, inDrive}) {
            Reply refused = apply(student, next);
            assertThat(refused.status()).isEqualTo(422);
            assertThat(refused.text("message")).contains("already placed");
        }
        assertThat(applicationCount()).as("nothing is saved").isEqualTo(1);

        JsonNode shown = call("GET", "/jobs/" + standalone, student, null).body().get("eligibility");
        assertThat(shown.get("eligible").asBoolean()).isFalse();
        assertThat(shown.get("placed").asBoolean()).isTrue();
        for (JsonNode listed : call("GET", "/drives/" + driveId, student, null).body().get("jobs")) {
            assertThat(listed.get("eligibility").get("placed").asBoolean()).isTrue();
        }
        assertThat(apply(other, inDrive).status()).as("others are not affected").isEqualTo(201);
    }

    @Test
    void beingShortlistedOrRejectedDoesNotStopOtherApplications() {
        saveProfile("POST", 9.0, 2027);
        String path = "/company/applications/" + applyOk(student, publishedJob(companyA));

        call("PATCH", path + "/shortlist", companyA, null);
        applyOk(student, publishedJob(companyB));
        call("PATCH", path + "/reject", companyA, REASON);
        applyOk(student, publishedJob(companyB));
    }

    // ---------- Company ----------

    @Test
    void companyMovesACandidateToSelectedEvenAfterTheJobCloses() {
        saveProfile("POST", 9.0, 2027);
        long jobId = publishedJob(companyA);
        long id = applyOk(student, jobId);
        String path = "/company/applications/" + id;
        call("PATCH", "/company/jobs/" + jobId + "/close", companyA, null);

        Reply list = call("GET", "/company/jobs/" + jobId + "/applications", companyA, null);
        assertThat(list.body().size()).isEqualTo(1);
        assertThat(list.body().get(0).get("rollNumber").asString()).isEqualTo("B200001");
        assertThat(list.body().get(0).get("email").asString()).isEqualTo("student@example.com");
        assertThat(list.raw()).doesNotContain("password").doesNotContain("phone").doesNotContain("$2a$");

        assertThat(call("PATCH", path + "/select", companyA, null).status()).as("skips shortlist").isEqualTo(409);
        assertThat(call("PATCH", path + "/shortlist", companyA, null).text("status")).isEqualTo("SHORTLISTED");
        assertThat(call("PATCH", path + "/shortlist", companyA, null).status()).isEqualTo(409);
        assertThat(call("PATCH", path + "/select", companyA, null).text("status")).isEqualTo("SELECTED");

        assertThat(call("PATCH", path + "/reject", companyA, REASON).status()).isEqualTo(409);
        assertThat(call("PATCH", "/students/me/applications/" + id + "/withdraw", student, null).status())
            .isEqualTo(409);
        assertThat(call("GET", "/students/me/applications/" + id, student, null).text("status"))
            .isEqualTo("SELECTED");
    }

    @Test
    void companyCanRejectAppliedAndShortlistedCandidates() {
        saveProfile("POST", 9.0, 2027);
        String other = eligibleStudent("other");
        long jobId = publishedJob(companyA);
        long applied = applyOk(student, jobId);
        long shortlisted = applyOk(other, jobId);
        call("PATCH", "/company/applications/" + shortlisted + "/shortlist", companyA, null);

        for (long id : new long[] {applied, shortlisted}) {
            assertThat(call("PATCH", "/company/applications/" + id + "/reject", companyA, REASON).text("status"))
                .isEqualTo("REJECTED");
        }
        assertThat(call("PATCH", "/students/me/applications/" + applied + "/withdraw", student, null).status())
            .isEqualTo(409);
    }

    @Test
    void anotherCompanyCannotSeeOrChangeApplicants() {
        saveProfile("POST", 9.0, 2027);
        long jobId = publishedJob(companyA);
        String path = "/company/applications/" + applyOk(student, jobId);

        assertThat(call("GET", path, companyB, null).status()).isEqualTo(404);
        assertThat(call("GET", "/company/jobs/" + jobId + "/applications", companyB, null).status()).isEqualTo(404);
        assertThat(call("GET", "/company/applications", companyB, null).body().size()).isZero();
        for (String action : List.of("shortlist", "select", "reject")) {
            assertThat(call("PATCH", path + "/" + action, companyB, REASON).status()).isEqualTo(404);
        }
        assertThat(call("GET", path, companyA, null).text("status")).isEqualTo("APPLIED");
    }

    // ---------- Rejection details ----------

    @Test
    void aRejectionNeedsAReason() {
        saveProfile("POST", 9.0, 2027);
        String path = "/company/applications/" + applyOk(student, publishedJob(companyA));

        assertThat(call("PATCH", path + "/reject", companyA, null).status()).isEqualTo(400);
        for (String reason : List.of("", "   ", "x".repeat(501))) {
            Reply reply = call("PATCH", path + "/reject", companyA, Map.of("reason", reason));
            assertThat(reply.status()).isEqualTo(400);
            assertThat(reply.body().get("errors").has("reason")).isTrue();
        }
        assertThat(call("GET", path, companyA, null).text("status")).isEqualTo("APPLIED");
        assertThat(call("PATCH", path + "/reject", companyA, Map.of("reason", "x".repeat(500))).status()).isEqualTo(200);
    }

    @Test
    void onlyTheCompanyAndTheTpoSeeTheReason() {
        saveProfile("POST", 9.0, 2027);
        long jobId = publishedJob(companyA);
        long id = applyOk(student, jobId);

        Reply rejected = call("PATCH", "/company/applications/" + id + "/reject", companyA,
            Map.of("reason", "  Weak in secret-topic  "));

        for (Reply reply : List.of(rejected,
                call("GET", "/company/applications/" + id, companyA, null),
                call("GET", "/tpo/applications/" + id, tpo, null))) {
            assertThat(reply.text("rejectionReason")).isEqualTo("Weak in secret-topic");
            assertThat(reply.text("rejectedByName")).isNotBlank();
            assertThat(reply.text("rejectedAt")).isNotBlank();
        }
        assertThat(call("GET", "/company/applications/" + id, companyB, null).raw()).doesNotContain("secret-topic");

        for (String page : List.of("/students/me/applications", "/students/me/applications/" + id, "/jobs/" + jobId,
                "/students/me/dashboard", "/notifications")) {
            Reply reply = call("GET", page, student, null);
            assertThat(reply.status()).as(page).isEqualTo(200);
            assertThat(reply.raw()).as(page).doesNotContain("secret-topic").doesNotContain("rejectionReason")
                .doesNotContain("rejectedBy");
        }
        assertThat(jdbc.queryForList("SELECT title || message FROM notifications", String.class))
            .noneMatch(text -> text.contains("secret-topic"));
    }

    // ---------- TPO and access by role ----------

    @Test
    void tpoCanMonitorButNotChangeApplications() {
        saveProfile("POST", 9.0, 2027);
        long id = applyOk(student, publishedJob(companyA));

        assertThat(call("GET", "/tpo/applications", tpo, null).body().size()).isEqualTo(1);
        assertThat(call("GET", "/tpo/applications/" + id, tpo, null).text("companyName")).isEqualTo("Company A");
        assertThat(call("GET", "/tpo/applications/999999", tpo, null).status()).isEqualTo(404);

        for (String action : List.of("shortlist", "select", "reject", "withdraw")) {
            assertThat(call("PATCH", "/tpo/applications/" + id + "/" + action, tpo, null).status()).isEqualTo(403);
        }
        assertThat(call("PUT", "/tpo/applications/" + id, tpo, Map.of("status", "SELECTED")).status()).isEqualTo(403);
        assertThat(call("GET", "/tpo/applications/" + id, tpo, null).text("status")).isEqualTo("APPLIED");
    }

    @Test
    void applicationEndpointsRejectWrongRolesAndAnonymousUsers() {
        String[][] rules = {
            // method, path, the only role allowed
            {"POST", "/jobs/1/apply", "STUDENT"},
            {"GET", "/students/me/applications", "STUDENT"},
            {"GET", "/students/me/applications/1", "STUDENT"},
            {"PATCH", "/students/me/applications/1/withdraw", "STUDENT"},
            {"GET", "/students/me/dashboard", "STUDENT"},
            {"GET", "/company/applications", "COMPANY"},
            {"GET", "/company/applications/1", "COMPANY"},
            {"GET", "/company/jobs/1/applications", "COMPANY"},
            {"PATCH", "/company/applications/1/shortlist", "COMPANY"},
            {"PATCH", "/company/applications/1/select", "COMPANY"},
            {"PATCH", "/company/applications/1/reject", "COMPANY"},
            {"GET", "/company/dashboard", "COMPANY"},
            {"GET", "/tpo/applications", "TPO"},
            {"GET", "/tpo/applications/1", "TPO"},
            {"GET", "/tpo/dashboard", "TPO"},
        };
        Map<String, String> tokens = Map.of("TPO", tpo, "COMPANY", companyA, "STUDENT", student);

        for (String[] rule : rules) {
            String name = rule[0] + " " + rule[1];
            assertThat(call(rule[0], rule[1], null, null).status()).as(name + " anonymous").isEqualTo(401);

            tokens.forEach((role, token) -> {
                int status = call(rule[0], rule[1], token, rule[1].endsWith("/reject") ? REASON : null).status();
                if (role.equals(rule[2])) {
                    assertThat(status).as(name + " as " + role).isNotIn(401, 403, 405, 500);
                } else {
                    assertThat(status).as(name + " as " + role).isEqualTo(403);
                }
            });
        }
    }

    // ---------- Dashboards ----------

    @Test
    void dashboardsAreAllZeroWithoutData() {
        JsonNode result = call("GET", "/tpo/dashboard", tpo, null).body();

        assertThat(result.get("totalStudents").asLong()).isZero();
        assertThat(result.get("totalCompanies").asLong()).isEqualTo(2);
        assertThat(result.get("jobs").get("total").asLong()).isZero();
        assertThat(result.get("applications").get("total").asLong()).isZero();
        assertThat(result.get("placedStudents").asLong()).isZero();
        assertThat(result.get("placementPercentage").isNull()).as("no student, so no rate").isTrue();

        assertThat(call("GET", "/company/dashboard", companyA, null).body().get("jobs").get("total").asLong()).isZero();
        assertThat(call("GET", "/students/me/dashboard", student, null).body()
            .get("applications").get("total").asLong()).isZero();
    }

    @Test
    void aStudentSelectedTwiceCountsAsOnePlacedStudent() {
        saveProfile("POST", 9.0, 2027);
        String second = eligibleStudent("second");
        eligibleStudent("third");
        long jobA = publishedJob(companyA);
        long jobB = publishedJob(companyB);
        createJob(companyA, job(TODAY));

        // Both applications were sent before the first selection.
        long first = applyOk(student, jobA);
        long both = applyOk(student, jobB);
        select(companyA, first);
        select(companyB, both);
        applyOk(second, jobA);

        JsonNode result = call("GET", "/tpo/dashboard", tpo, null).body();
        assertThat(result.get("totalStudents").asLong()).isEqualTo(3);
        assertThat(result.get("verification").get("verified").asLong()).isEqualTo(3);
        assertThat(result.get("studentsByBranch").get(0).get("students").asLong()).isEqualTo(3);
        assertThat(result.get("applications").get("total").asLong()).isEqualTo(3);
        assertThat(result.get("applications").get("selected").asLong()).as("offers").isEqualTo(2);
        assertThat(result.get("placedStudents").asLong()).as("people").isEqualTo(1);
        assertThat(result.get("placementPercentage").asDouble()).isEqualTo(33.3);

        JsonNode company = call("GET", "/company/dashboard", companyA, null).body();
        assertThat(company.get("jobs").get("total").asLong()).isEqualTo(2);
        assertThat(company.get("jobs").get("open").asLong()).isEqualTo(1);
        assertThat(company.get("jobs").get("draft").asLong()).isEqualTo(1);
        assertThat(company.get("applications").get("total").asLong()).isEqualTo(2);
        assertThat(company.get("applications").get("pending").asLong()).isEqualTo(1);
        assertThat(company.get("applications").get("selected").asLong()).isEqualTo(1);

        assertThat(call("GET", "/students/me/dashboard", student, null).body()
            .get("applications").get("selected").asLong()).isEqualTo(2);
    }

    // ---------- Helpers ----------

    private Reply apply(String token, long jobId) {
        return call("POST", "/jobs/" + jobId + "/apply", token, null);
    }

    private long applyOk(String token, long jobId) {
        Reply reply = apply(token, jobId);
        assertThat(reply.status()).isEqualTo(201);
        return reply.body().get("id").asLong();
    }

    private void select(String company, long id) {
        call("PATCH", "/company/applications/" + id + "/shortlist", company, null);
        assertThat(call("PATCH", "/company/applications/" + id + "/select", company, null).status()).isEqualTo(200);
    }

    private int applicationCount() {
        return jdbc.queryForObject("SELECT count(*) FROM applications", Integer.class);
    }
}
