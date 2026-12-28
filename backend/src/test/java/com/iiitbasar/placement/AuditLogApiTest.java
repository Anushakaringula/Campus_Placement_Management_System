package com.iiitbasar.placement;

import com.iiitbasar.placement.enums.AuditAction;
import com.iiitbasar.placement.enums.JobStatus;
import com.iiitbasar.placement.service.ApplicationService;
import com.iiitbasar.placement.service.AuditService;
import com.iiitbasar.placement.service.JobService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.IllegalTransactionStateException;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Every kind of action writes the right record, failed actions write none, and nothing can change one. */
class AuditLogApiTest extends ConcurrencyTestSupport {

    @Autowired
    private AuditService auditService;

    @Autowired
    private ApplicationService applicationService;

    @Autowired
    private JobService jobService;

    /** Forgets the records of createUsers(), so each test sees only its own. */
    @BeforeEach
    void startWithAnEmptyLog() {
        clearLog();
    }

    private void clearLog() {
        jdbc.execute("""
            ALTER TABLE audit_logs DISABLE TRIGGER audit_logs_append_only;
            TRUNCATE audit_logs;
            ALTER TABLE audit_logs ENABLE TRIGGER audit_logs_append_only""");
    }

    private List<String> actions() {
        return jdbc.queryForList("SELECT action FROM audit_logs ORDER BY id", String.class);
    }

    private Reply search(String query) {
        return call("GET", "/tpo/audit-logs" + query, tpo, null);
    }

    /** The newest record of that kind, read through the API. */
    private JsonNode latest(AuditAction action) {
        JsonNode items = search("?action=" + action).body().get("items");
        assertThat(items.size()).as("records of " + action).isPositive();
        Reply reply = call("GET", "/tpo/audit-logs/" + items.get(0).get("id").asLong(), tpo, null);
        assertThat(reply.status()).isEqualTo(200);
        return reply.body();
    }

    private void assertChange(AuditAction action, String actorRole, String before, String after) {
        JsonNode log = latest(action);
        assertThat(log.get("actorRole").asString()).isEqualTo(actorRole);
        assertThat(log.get("resourceType").asString()).isEqualTo(action.resource().name());
        assertThat(log.get("previousState").toString()).isEqualTo(before);
        assertThat(log.get("newState").toString()).isEqualTo(after);
    }

    private void ok(Reply reply) {
        assertThat(reply.status()).as(reply.raw()).isBetween(200, 201);
    }

    private long applied() {
        saveProfile("POST", 9.0, 2027);
        Reply reply = call("POST", "/jobs/" + publishedJob(companyA) + "/apply", student,
            Map.of("resumeUrl", "https://files.example.com/private-resume"));
        ok(reply);
        return reply.body().get("id").asLong();
    }

    private Reply decide(long applicationId, String decision) {
        return call("PATCH", "/company/applications/" + applicationId + "/" + decision, companyA, Map.of("reason", "Not a match"));
    }


    // ---------- What each module records ----------

    @Test
    void studentReview() {
        Map<String, Object> profile = profile("B200001", 9.0, 2027);
        ok(call("POST", "/students/me", student, profile));
        long id = jdbc.queryForObject("SELECT id FROM students", Long.class);
        assertThat(actions()).isEmpty();

        ok(call("PATCH", "/tpo/students/" + id + "/verify", tpo, profile));
        assertChange(AuditAction.STUDENT_VERIFIED, "TPO", "{\"status\":\"PENDING\"}", "{\"status\":\"VERIFIED\"}");

        JsonNode log = latest(AuditAction.STUDENT_VERIFIED);
        assertThat(log.get("actorId").asLong()).isEqualTo(userId("tpo@example.com"));
        assertThat(log.get("actorName").asString()).isEqualTo("Test User");
        assertThat(log.get("resourceId").asLong()).isEqualTo(id);
        assertThat(log.get("resourceLabel").asString()).isEqualTo("Test User (B200001)");
        assertThat(log.get("occurredAt").asString()).startsWith(TODAY.toString());

        ok(call("PATCH", "/tpo/students/" + id + "/reject", tpo, Map.of("reason", " Check CGPA ")));
        assertChange(AuditAction.STUDENT_RETURNED, "TPO", "{\"status\":\"VERIFIED\"}",
            "{\"reason\":\"Check CGPA\",\"status\":\"REJECTED\"}");

        ok(call("PUT", "/students/me", student, profile));
        assertChange(AuditAction.STUDENT_RESUBMITTED, "STUDENT",
            "{\"status\":\"REJECTED\"}", "{\"status\":\"PENDING\"}");

        // A pending profile that is saved again is not sent for review a second time.
        ok(call("PUT", "/students/me", student, profile));
        assertThat(actions()).containsExactly("STUDENT_VERIFIED", "STUDENT_RETURNED", "STUDENT_RESUBMITTED");
    }

    @Test
    void companyAccountsWithoutThePassword() {
        ok(createCompany("new@example.com", "New Company"));

        JsonNode created = latest(AuditAction.COMPANY_CREATED);
        assertThat(created.get("previousState").isNull()).isTrue();
        assertThat(created.get("newState").get("loginEmail").asString()).isEqualTo("new@example.com");
        String everything = jdbc.queryForObject("SELECT string_agg(a::text, ' ') FROM audit_logs a", String.class);
        assertThat(everything).doesNotContain(PASSWORD).doesNotContain("$2a$").doesNotContainIgnoringCase("password");

        String company = login("new@example.com");
        Map<String, Object> profile = Map.of("companyName", "New Company", "location", "Pune");
        ok(call("PUT", "/companies/me", company, profile));
        assertChange(AuditAction.COMPANY_UPDATED, "COMPANY", "{\"location\":null}", "{\"location\":\"Pune\"}");

        // Saving the same values again changes nothing, so nothing is recorded.
        ok(call("PUT", "/companies/me", company, profile));
        assertThat(actions()).containsExactly("COMPANY_CREATED", "COMPANY_UPDATED");
    }

    @Test
    void jobs() {
        Map<String, Object> request = job(TODAY.plusDays(5));
        long id = createJob(companyA, request);
        JsonNode created = latest(AuditAction.JOB_CREATED);
        assertThat(created.get("resourceLabel").asString()).isEqualTo("Software Engineer (Company A)");
        assertThat(created.get("newState").get("graduationYears").toString()).isEqualTo("[\"2027\"]");

        // Unchanged: 8.0 in the request and 8.00 in the database are the same number.
        ok(call("PUT", "/company/jobs/" + id, companyA, request));
        assertThat(actions()).containsExactly("JOB_CREATED");

        request.put("salary", 900000.5);
        request.put("requiredSkills", List.of("SQL", "Java"));
        ok(call("PUT", "/company/jobs/" + id, companyA, request));
        assertChange(AuditAction.JOB_UPDATED, "COMPANY", "{\"salary\":850000,\"requiredSkills\":[]}",
            "{\"salary\":900000.5,\"requiredSkills\":[\"Java\",\"SQL\"]}");

        ok(call("PATCH", "/company/jobs/" + id + "/publish", companyA, null));
        assertChange(AuditAction.JOB_PUBLISHED, "COMPANY", "{\"status\":\"DRAFT\"}", "{\"status\":\"PUBLISHED\"}");
        ok(call("PATCH", "/company/jobs/" + id + "/close", companyA, null));
        assertChange(AuditAction.JOB_CLOSED, "COMPANY", "{\"status\":\"PUBLISHED\"}", "{\"status\":\"CLOSED\"}");
    }

    @Test
    void slots() {
        LocalDate day = TODAY.plusDays(8);
        long id = createSlot(day, "09:00", "13:00");
        ok(call("PUT", "/tpo/slots/" + id, tpo, Map.of("startAt", day + "T09:00", "endAt", day + "T12:00")));
        assertChange(AuditAction.SLOT_UPDATED, "TPO",
            "{\"endAt\":\"" + day + "T13:00\"}", "{\"endAt\":\"" + day + "T12:00\"}");
        ok(call("PATCH", "/tpo/slots/" + id + "/block", tpo, Map.of("reason", "Exams")));
        assertChange(AuditAction.SLOT_BLOCKED, "TPO", "{\"status\":\"AVAILABLE\",\"blockReason\":null}",
            "{\"status\":\"BLOCKED\",\"blockReason\":\"Exams\"}");
        ok(call("PATCH", "/tpo/slots/" + id + "/unblock", tpo, null));
        assertThat(actions()).containsExactly("SLOT_CREATED", "SLOT_UPDATED", "SLOT_BLOCKED", "SLOT_UNBLOCKED");
    }

    @Test
    void bookingsAndTheDriveTheyCreate() {
        long slot = createSlot(TODAY.plusDays(8), "09:00", "13:00");
        long other = createSlot(TODAY.plusDays(9), "09:00", "13:00");
        clearLog();

        ok(cancelRequest(companyA, pendingRequest(companyA, slot)));
        ok(reject(pendingRequest(companyA, slot)));
        assertChange(AuditAction.BOOKING_REJECTED, "TPO", "{\"status\":\"PENDING\"}",
            "{\"reason\":\"Exams that week\",\"status\":\"REJECTED\"}");

        long drive = confirmedDrive(companyA, slot);
        assertChange(AuditAction.BOOKING_APPROVED, "TPO", "{\"status\":\"PENDING\"}",
            "{\"status\":\"APPROVED\",\"driveId\":" + drive + "}");
        assertThat(latest(AuditAction.DRIVE_CREATED).get("resourceId").asLong()).isEqualTo(drive);

        ok(rescheduleDrive(drive, other));
        assertThat(latest(AuditAction.DRIVE_RESCHEDULED).get("newState").propertyNames())
            .containsExactlyInAnyOrder("startAt", "endAt");
        ok(call("PATCH", "/tpo/drives/" + drive + "/cancel", tpo, null));
        assertChange(AuditAction.BOOKING_CANCELLED, "TPO", "{\"status\":\"APPROVED\"}", "{\"status\":\"CANCELLED\"}");

        assertThat(actions()).containsExactly(
            "BOOKING_REQUESTED", "BOOKING_CANCELLED", "BOOKING_REQUESTED", "BOOKING_REJECTED",
            "BOOKING_REQUESTED", "DRIVE_CREATED", "BOOKING_APPROVED", "DRIVE_RESCHEDULED",
            "DRIVE_CANCELLED", "BOOKING_CANCELLED");
    }

    @Test
    void driveManagement() {
        long id = createDrive("Company A");
        ok(call("PUT", "/tpo/drives/" + id, tpo, Map.of("title", "Winter drive", "mode", "ONLINE",
            "registrationDeadline", TODAY.plusDays(5).toString())));
        assertChange(AuditAction.DRIVE_UPDATED, "TPO",
            "{\"mode\":\"OFFLINE\",\"title\":null,\"venue\":\"Main hall\"}",
            "{\"mode\":\"ONLINE\",\"title\":\"Winter drive\",\"venue\":null}");
        ok(call("PATCH", "/tpo/drives/" + id + "/start", tpo, null));
        ok(call("PATCH", "/tpo/drives/" + id + "/complete", tpo, null));
        assertThat(actions()).containsExactly(
            "SLOT_CREATED", "DRIVE_CREATED", "DRIVE_UPDATED", "DRIVE_STARTED", "DRIVE_COMPLETED");
    }

    @Test
    void applicationsAndInterviewsWithoutPrivateContent() {
        long application = applied();
        assertThat(latest(AuditAction.APPLICATION_SUBMITTED).get("newState").toString())
            .isEqualTo("{\"status\":\"APPLIED\",\"resumeLink\":\"Hidden\"}");
        ok(decide(application, "shortlist"));

        String interviews = "/company/applications/" + application + "/interviews";
        Reply first = call("POST", interviews, companyA, online("Technical"));
        ok(first);
        long id = first.body().get("id").asLong();
        Map<String, Object> newLink = online("Technical");
        newLink.put("meetingLink", "https://meet.example.com/other");
        ok(call("PUT", "/company/interviews/" + id, companyA, newLink));
        assertChange(AuditAction.INTERVIEW_RESCHEDULED, "COMPANY",
            "{\"meetingLink\":\"Hidden\"}", "{\"meetingLink\":\"Hidden\"}");

        startNow(id);
        ok(call("PATCH", "/company/interviews/" + id + "/complete", companyA, Map.of("feedback", "Weak in SQL")));
        assertChange(AuditAction.INTERVIEW_COMPLETED, "COMPANY",
            "{\"status\":\"SCHEDULED\"}", "{\"status\":\"COMPLETED\",\"feedback\":\"Hidden\"}");

        long hr = call("POST", interviews, companyA, offline("HR")).body().get("id").asLong();
        ok(decide(application, "select"));
        assertChange(AuditAction.APPLICATION_SELECTED, "COMPANY",
            "{\"status\":\"SHORTLISTED\"}", "{\"status\":\"SELECTED\"}");
        // The other interview was cancelled by the selection, and its own history says so.
        assertChange(AuditAction.INTERVIEW_CANCELLED, "COMPANY", "{\"status\":\"SCHEDULED\"}",
            "{\"reason\":\"The application was selected\",\"status\":\"CANCELLED\"}");
        assertThat(latest(AuditAction.INTERVIEW_CANCELLED).get("resourceId").asLong()).isEqualTo(hr);
        assertThat(jdbc.queryForList("SELECT status FROM interviews ORDER BY id", String.class))
            .containsExactly("COMPLETED", "CANCELLED");

        String everything = jdbc.queryForObject("SELECT string_agg(a::text, ' ') FROM audit_logs a", String.class);
        assertThat(everything).doesNotContain("meet.example.com", "private-resume", "Weak in SQL");
    }

    @Test
    void aRejectionIsRecordedWithItsReason() {
        ok(decide(applied(), "reject"));
        assertChange(AuditAction.APPLICATION_REJECTED, "COMPANY",
            "{\"status\":\"APPLIED\"}", "{\"reason\":\"Not a match\",\"status\":\"REJECTED\"}");
    }

    @Test
    void withdrawingIsRecordedForTheStudent() {
        ok(call("PATCH", "/students/me/applications/" + applied() + "/withdraw", student, null));
        assertChange(AuditAction.APPLICATION_WITHDRAWN, "STUDENT",
            "{\"status\":\"APPLIED\"}", "{\"status\":\"WITHDRAWN\"}");
    }


    // ---------- Same transaction ----------

    @Test
    void refusedActionsAreNotRecorded() {
        long application = applied();
        long job = createJob(companyA, Map.of("title", "Incomplete"));
        clearLog();

        assertThat(decide(application, "select").status()).isEqualTo(409);
        assertThat(call("PATCH", "/company/applications/" + application + "/reject", companyB, Map.of("reason", "Not a match")).status())
            .isEqualTo(404);
        assertThat(call("PATCH", "/company/jobs/" + job + "/publish", companyA, null).status()).isEqualTo(400);
        assertThat(createCompany("a@example.com", "Copy").status()).isEqualTo(409);

        assertThat(actions()).isEmpty();
    }

    @Test
    void aRollbackRemovesTheRecordToo() {
        long job = publishedJob(companyA);
        clearLog();

        assertThatThrownBy(() -> inTransaction(() -> {
            jobService.closeJob(userId("a@example.com"), job);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_logs", Integer.class)).isEqualTo(1);
            throw new IllegalStateException("something fails later");
        })).hasMessage("something fails later");

        assertThat(actions()).isEmpty();
        assertThat(jdbc.queryForObject("SELECT status FROM jobs WHERE id = ?", String.class, job))
            .isEqualTo("PUBLISHED");
    }

    @Test
    void withoutItsRecordTheActionDoesNotHappen() {
        long application = applied();
        jdbc.execute("ALTER TABLE audit_logs ADD CONSTRAINT refuse_all CHECK (false) NOT VALID");
        try {
            assertThat(decide(application, "shortlist").status()).isEqualTo(500);
            assertThat(decide(application, "reject").status()).isEqualTo(500);
        } finally {
            jdbc.execute("ALTER TABLE audit_logs DROP CONSTRAINT refuse_all");
        }
        assertThat(jdbc.queryForObject("SELECT count(rejection_reason) FROM applications", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT status FROM applications", String.class)).isEqualTo("APPLIED");
    }

    @Test
    void recordingNeedsATransaction() {
        assertThatThrownBy(() -> auditService.recordStatus(userId("tpo@example.com"), AuditAction.JOB_CLOSED,
            1L, "x", JobStatus.PUBLISHED, JobStatus.CLOSED))
            .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void competingDecisionsLeaveOneRecordWithTheRealPreviousState() throws Exception {
        long application = applied();
        ok(decide(application, "shortlist"));
        clearLog();

        List<Integer> statuses = race(6, i -> () -> decide(application, i % 2 == 0 ? "select" : "reject").status());

        assertThat(statuses).containsOnlyOnce(200);
        assertThat(actions()).hasSize(1);
        assertThat(jdbc.queryForObject("SELECT previous_state->>'status' FROM audit_logs", String.class))
            .isEqualTo("SHORTLISTED");
        assertThat(jdbc.queryForObject("SELECT new_state->>'status' FROM audit_logs", String.class))
            .isEqualTo(jdbc.queryForObject("SELECT status FROM applications", String.class));
    }

    @Test
    void theRecordShowsTheStateThatWasReallyReplaced() {
        long application = applied();
        ok(decide(application, "shortlist"));

        // The rejection waits for the withdrawal, and is then refused.
        Reply rejection = whileHolding(
            () -> applicationService.withdraw(userId("student@example.com"), application),
            () -> decide(application, "reject"));

        assertThat(rejection.status()).isEqualTo(409);
        assertThat(actions()).endsWith("APPLICATION_SHORTLISTED", "APPLICATION_WITHDRAWN");
    }


    // ---------- Append-only ----------

    @ParameterizedTest
    @ValueSource(strings = {
        "UPDATE audit_logs SET actor_name = 'Somebody else'", "DELETE FROM audit_logs", "TRUNCATE audit_logs"})
    void theDatabaseRefusesChanges(String statement) {
        publishedJob(companyA);

        assertThatThrownBy(() -> jdbc.execute(statement)).hasMessageContaining("append-only");
        assertThat(actions()).containsExactly("JOB_CREATED", "JOB_PUBLISHED");
    }

    @Test
    void recordsKeepTheNameOfTheirTime() {
        publishedJob(companyA);
        jdbc.update("UPDATE users SET name = 'Renamed' WHERE email = 'a@example.com'");

        assertThat(latest(AuditAction.JOB_PUBLISHED).get("actorName").asString()).isEqualTo("Test Rep");
    }


    // ---------- Access ----------

    @Test
    void onlyTheTpoCanReadAndNobodyCanWrite() {
        publishedJob(companyA);
        long id = jdbc.queryForObject("SELECT max(id) FROM audit_logs", Long.class);

        for (String path : List.of("/tpo/audit-logs", "/tpo/audit-logs/" + id)) {
            assertThat(call("GET", path, tpo, null).status()).isEqualTo(200);
            assertThat(call("GET", path, companyA, null).status()).isEqualTo(403);
            assertThat(call("GET", path, student, null).status()).isEqualTo(403);
            assertThat(call("GET", path, null, null).status()).isEqualTo(401);
            for (String method : List.of("POST", "PUT", "PATCH", "DELETE")) {
                assertThat(call(method, path, tpo, Map.of()).status()).as(method + " " + path).isEqualTo(403);
            }
        }
        assertThat(call("GET", "/tpo/audit-logs/999999", tpo, null).status()).isEqualTo(404);
    }


    // ---------- Search ----------

    /** Inserting is allowed by the trigger, so tests can choose the time and the names. */
    private void insert(String actor, String role, AuditAction action, long resourceId, String label, String time) {
        jdbc.update("""
            INSERT INTO audit_logs (occurred_at, actor_id, actor_name, actor_role, action,
                                    resource_type, resource_id, resource_label, new_state)
            VALUES (?::timestamp, 1, ?, ?, ?, ?, ?, ?, '{}')""",
            time, actor, role, action.name(), action.resource().name(), resourceId, label);
    }

    private List<String> labels(String query) {
        Reply reply = search(query);
        assertThat(reply.status()).as(reply.raw()).isEqualTo(200);
        JsonNode items = reply.body().get("items");
        return IntStream.range(0, items.size()).mapToObj(i -> items.get(i).get("resourceLabel").asString()).toList();
    }

    private void insertFour() {
        insert("Asha", "TPO", AuditAction.STUDENT_VERIFIED, 7, "one", "2026-01-10T00:00");
        insert("Bela", "COMPANY", AuditAction.JOB_PUBLISHED, 7, "two 100%", "2026-01-10T23:59:59.9");
        insert("Chitra", "COMPANY", AuditAction.JOB_CLOSED, 8, "three_x", "2026-01-11T00:00");
        insert("Asha", "TPO", AuditAction.DRIVE_CREATED, 9, "four", "2026-01-12T10:00");
    }

    @Test
    void filtersCombine() {
        insertFour();

        assertThat(labels("")).containsExactly("four", "three_x", "two 100%", "one");
        assertThat(labels("?role=TPO")).containsExactly("four", "one");
        assertThat(labels("?action=JOB_CLOSED")).containsExactly("three_x");
        assertThat(labels("?resourceType=JOB")).containsExactly("three_x", "two 100%");
        assertThat(labels("?resourceType=JOB&resourceId=7")).containsExactly("two 100%");
        assertThat(labels("?role=TPO&from=2026-01-11")).containsExactly("four");
        assertThat(labels("?role=STUDENT")).isEmpty();
        // Empty parameters mean "no filter".
        assertThat(labels("?role=&action=&from=&to=&search=")).hasSize(4);
    }

    @Test
    void bothDatesAreIncluded() {
        insertFour();

        assertThat(labels("?from=2026-01-10&to=2026-01-10")).containsExactly("two 100%", "one");
        assertThat(labels("?to=2026-01-11")).containsExactly("three_x", "two 100%", "one");
        assertThat(search("?from=2026-01-12&to=2026-01-10").body().get("errors").has("from")).isTrue();
    }

    @Test
    void searchIgnoresCaseAndTreatsWildcardsAsText() {
        insertFour();

        assertThat(labels("?search=aSHA")).containsExactly("four", "one");
        assertThat(labels("?search=thr")).containsExactly("three_x");
        assertThat(labels("?search=%25")).containsExactly("two 100%");
        assertThat(labels("?search=_")).containsExactly("three_x");
        assertThat(labels("?search=%5C")).isEmpty();
        assertThat(labels("?search='%20OR%20'1'='1")).isEmpty();
    }

    @Test
    void sortingAndPages() {
        insertFour();

        assertThat(labels("?sort=OLDEST")).containsExactly("one", "two 100%", "three_x", "four");
        assertThat(labels("?sort=ACTOR")).containsExactly("four", "one", "two 100%", "three_x");
        assertThat(labels("?sort=ACTION")).containsExactly("four", "three_x", "two 100%", "one");

        assertThat(labels("?size=3&page=1")).containsExactly("one");
        JsonNode page = search("?size=3&page=1").body();
        assertThat(page.get("totalItems").asLong()).isEqualTo(4);
        assertThat(page.get("totalPages").asInt()).isEqualTo(2);
        assertThat(labels("?page=1000000&size=100")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"action=NOPE", "role=ADMIN", "sort=password", "resourceId=x", "from=yesterday",
        "page=-1", "size=0", "size=101"})
    void invalidParametersAreExplained(String parameter) {
        Reply reply = search("?" + parameter);

        assertThat(reply.status()).isEqualTo(400);
        assertThat(reply.body().get("errors").has(parameter.substring(0, parameter.indexOf('=')))).isTrue();
        assertThat(reply.raw()).doesNotContain("java.", "com.iiitbasar");
    }

    @Test
    void anIdThatIsNotANumberIsABadRequest() {
        assertThat(search("/abc").status()).isEqualTo(400);
    }
}
