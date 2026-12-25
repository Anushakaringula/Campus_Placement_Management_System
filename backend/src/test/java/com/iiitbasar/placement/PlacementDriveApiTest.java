package com.iiitbasar.placement;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Drive management by the TPO, jobs in drives, and the effect on applying. */
class PlacementDriveApiTest extends ApiTestSupport {

    // ---------- Creating and editing ----------

    @Test
    void tpoCreatesAndEditsAScheduledDriveButNeverItsCompany() {
        Map<String, Object> request = drive("Company A", TODAY.plusDays(10), TODAY.plusDays(5));
        request.putAll(Map.of("status", "COMPLETED", "driveDate", "2099-01-01", "title", " Winter drive "));
        Reply created = call("POST", "/tpo/drives", tpo, request);

        assertThat(created.status()).isEqualTo(201);
        assertThat(created.text("status")).as("client status is ignored").isEqualTo("SCHEDULED");
        assertThat(created.text("companyName")).isEqualTo("Company A");
        assertThat(created.text("title")).isEqualTo("Winter drive");
        assertThat(created.text("driveDate")).as("the date comes from the slot").isEqualTo(TODAY.plusDays(10).toString());
        assertThat(created.text("startAt")).startsWith(TODAY.plusDays(10) + "T09:00");
        assertThat(created.text("endAt")).startsWith(TODAY.plusDays(10) + "T17:00");
        assertThat(created.text("venue")).isEqualTo("Main hall");
        assertThat(created.body().get("registrationOpen").asBoolean()).isTrue();
        assertThat(created.body().get("createdAt").isNull()).isFalse();

        String path = "/tpo/drives/" + id(created);
        request.putAll(Map.of("companyId", companyId("Company B"), "mode", "ONLINE", "venue", " ",
            "slotId", createSlot(TODAY.plusDays(20), "09:00", "17:00"), "startAt", "2099-01-01T09:00"));
        Reply edited = call("PUT", path, tpo, request);
        assertThat(edited.status()).isEqualTo(200);
        assertThat(edited.text("mode")).isEqualTo("ONLINE");
        assertThat(edited.body().get("venue").isNull()).isTrue();
        assertThat(edited.text("startAt")).as("editing cannot change the time").isEqualTo(created.text("startAt"));
        assertThat(edited.text("companyName")).as("the company never changes").isEqualTo("Company A");
        assertThat(call("GET", path, tpo, null).body().get("drive").get("companyName").asString()).isEqualTo("Company A");
    }

    @Test
    void datesAndVenueAreValidated() {
        assertThat(errors(Map.of()))
            .containsExactlyInAnyOrder("companyId", "slotId", "registrationDeadline", "mode");

        Map<String, Object> request = drive("Company A", TODAY.plusDays(2), TODAY);
        for (LocalDate deadline : List.of(TODAY.minusDays(1), TODAY.plusDays(3))) {
            request.put("registrationDeadline", deadline.toString());
            assertThat(errors(request)).containsExactly("registrationDeadline");
        }
        request.put("registrationDeadline", TODAY.toString());
        for (String mode : List.of("OFFLINE", "HYBRID")) {
            request.putAll(Map.of("mode", mode, "venue", "  "));
            assertThat(errors(request)).as(mode).containsExactly("venue");
        }
        request.putAll(Map.of("mode", "ONLINE", "venue", "Main hall"));
        assertThat(errors(request)).containsExactly("venue");
        request.putAll(Map.of("mode", "OFFLINE", "venue", "x".repeat(256)));
        assertThat(errors(request)).containsExactly("venue");

        request.putAll(Map.of("mode", "ELSEWHERE", "venue", "Main hall"));
        assertThat(call("POST", "/tpo/drives", tpo, request).status()).isEqualTo(400);
        request.putAll(Map.of("mode", "OFFLINE", "companyId", 999999));
        assertThat(call("POST", "/tpo/drives", tpo, request).status()).isEqualTo(404);

        // Every refused attempt left the slot free. A deadline of today is allowed.
        request.put("companyId", companyId("Company A"));
        assertThat(call("POST", "/tpo/drives", tpo, request).status()).isEqualTo(201);
    }

    @Test
    void venueCanStillBeCorrectedAfterRegistrationCloses() {
        Map<String, Object> request = drive("Company A", TODAY.plusDays(3), TODAY.plusDays(1));
        String path = "/tpo/drives/" + id(call("POST", "/tpo/drives", tpo, request));
        jdbc.update("UPDATE placement_drives SET registration_deadline = ?", TODAY.minusDays(1));

        request.putAll(Map.of("registrationDeadline", TODAY.minusDays(1).toString(), "venue", "Block B"));
        Reply edited = call("PUT", path, tpo, request);
        assertThat(edited.text("venue")).isEqualTo("Block B");
        assertThat(edited.body().get("registrationOpen").asBoolean()).isFalse();

        request.put("registrationDeadline", TODAY.minusDays(2).toString());
        assertThat(call("PUT", path, tpo, request).status()).as("a different past date").isEqualTo(400);
    }

    // ---------- Lifecycle ----------

    @Test
    void statusFollowsTheAllowedTransitionsAndOnlyScheduledDrivesAreEditable() {
        Map<String, List<String>> allowed = Map.of(
            "SCHEDULED", List.of("start", "cancel"),
            "ONGOING", List.of("complete", "cancel"),
            "COMPLETED", List.of(),
            "CANCELLED", List.of());
        Map<String, String> results = Map.of("start", "ONGOING", "complete", "COMPLETED", "cancel", "CANCELLED");
        Map<String, Object> request = drive("Company A", TODAY.plusDays(3), TODAY.plusDays(1));
        long id = id(call("POST", "/tpo/drives", tpo, request));

        allowed.forEach((from, actions) -> results.forEach((action, to) -> {
            jdbc.update("UPDATE placement_drives SET status = ?", from);
            Reply reply = change(id, action);
            boolean valid = actions.contains(action);
            assertThat(reply.status()).as(from + " " + action).isEqualTo(valid ? 200 : 409);
            assertThat(jdbc.queryForObject("SELECT status FROM placement_drives", String.class))
                .isEqualTo(valid ? to : from);
        }));

        for (String status : allowed.keySet()) {
            jdbc.update("UPDATE placement_drives SET status = ?", status);
            assertThat(call("PUT", "/tpo/drives/" + id, tpo, request).status()).as("edit " + status)
                .isEqualTo(status.equals("SCHEDULED") ? 200 : 409);
        }
        assertThat(change(999999, "start").status()).isEqualTo(404);
    }

    // ---------- Access ----------

    @Test
    void endpointsRejectWrongRolesAndAnonymousUsers() {
        long id = createDrive("Company A");
        String[][] rules = {
            {"POST", "/tpo/drives", "TPO"},
            {"GET", "/tpo/drives", "TPO"},
            {"GET", "/tpo/drives/" + id, "TPO"},
            {"PUT", "/tpo/drives/" + id, "TPO"},
            {"PATCH", "/tpo/drives/" + id + "/reschedule", "TPO"},
            {"PATCH", "/tpo/drives/" + id + "/start", "TPO"},
            {"PATCH", "/tpo/drives/" + id + "/complete", "TPO"},
            {"PATCH", "/tpo/drives/" + id + "/cancel", "TPO"},
            {"GET", "/company/drives", "COMPANY"},
            {"GET", "/company/drives/" + id, "COMPANY"},
            {"GET", "/drives", "STUDENT"},
            {"GET", "/drives/" + id, "STUDENT"},
            // Nobody may write outside /tpo/drives.
            {"POST", "/company/drives", ""},
            {"PUT", "/company/drives/" + id, ""},
            {"PATCH", "/company/drives/" + id + "/cancel", ""},
            {"POST", "/drives", ""},
            {"DELETE", "/drives/" + id, ""},
        };
        Map<String, String> tokens = Map.of("TPO", tpo, "COMPANY", companyA, "STUDENT", student);

        for (String[] rule : rules) {
            String name = rule[0] + " " + rule[1];
            Object body = rule[0].startsWith("P") ? Map.of() : null;

            assertThat(call(rule[0], rule[1], null, body).status()).as(name + " anonymous").isEqualTo(401);
            tokens.forEach((role, token) -> {
                int status = call(rule[0], rule[1], token, body).status();
                if (role.equals(rule[2])) {
                    assertThat(status).as(name + " as " + role).isNotIn(401, 403);
                } else {
                    assertThat(status).as(name + " as " + role).isEqualTo(403);
                }
            });
        }
    }

    @Test
    void companiesSeeOnlyTheirOwnDrives() {
        long id = createDrive("Company A");

        assertThat(call("GET", "/company/drives", companyA, null).body().size()).isEqualTo(1);
        assertThat(call("GET", "/company/drives/" + id, companyA, null).status()).isEqualTo(200);
        assertThat(call("GET", "/company/drives", companyB, null).body().size()).isZero();
        assertThat(call("GET", "/company/drives/" + id, companyB, null).status()).isEqualTo(404);
    }

    @Test
    void studentsSeeOnlyScheduledAndOngoingDrivesWithPublishedJobs() {
        long id = createDrive("Company A");
        createJob(companyA, jobIn(id));
        long published = publishedJobIn(id);

        JsonNode jobs = call("GET", "/drives/" + id, student, null).body().get("jobs");
        assertThat(jobs.size()).as("drafts are hidden").isEqualTo(1);
        assertThat(jobs.get(0).get("id").asLong()).isEqualTo(published);
        assertThat(jobs.get(0).get("eligibility").get("profileComplete").asBoolean()).isFalse();
        assertThat(call("GET", "/tpo/drives/" + id, tpo, null).body().get("jobs").size()).isEqualTo(2);
        assertThat(call("GET", "/company/drives/" + id, companyA, null).body().get("jobs").size()).isEqualTo(2);

        change(id, "start");
        assertThat(call("GET", "/drives", student, null).body().size()).isEqualTo(1);
        change(id, "complete");
        assertThat(call("GET", "/drives", student, null).body().size()).isZero();
        assertThat(call("GET", "/drives/" + id, student, null).status()).isEqualTo(404);
    }

    // ---------- Jobs in drives ----------

    @Test
    void draftJobsCanJoinChangeAndLeaveADrive() {
        long id = createDrive("Company A");
        long jobId = createJob(companyA, jobIn(id));
        String path = "/company/jobs/" + jobId;
        assertThat(call("GET", path, companyA, null).body().get("drive").get("id").asLong()).isEqualTo(id);

        assertThat(call("PUT", path, companyA, job(TODAY.plusDays(5))).body().get("drive").isNull()).isTrue();
        assertThat(call("PUT", path, companyA, jobIn(id)).body().get("drive").get("id").asLong()).isEqualTo(id);

        call("PATCH", path + "/publish", companyA, null);
        assertThat(call("PUT", path, companyA, job(TODAY)).status()).as("published").isEqualTo(409);
    }

    @Test
    void jobsCannotJoinAnotherCompanysOrAnEndedDrive() {
        long other = createDrive("Company B");
        Reply crossCompany = call("POST", "/company/jobs", companyA, jobIn(other));
        Reply missing = call("POST", "/company/jobs", companyA, jobIn(999999));
        assertThat(crossCompany.status()).isEqualTo(404);
        assertThat(crossCompany.raw()).as("gives nothing away").isEqualTo(missing.raw());

        String draft = "/company/jobs/" + createJob(companyA, job(TODAY.plusDays(5)));
        assertThat(call("PUT", draft, companyA, jobIn(other)).status()).isEqualTo(404);

        long ended = createDrive("Company A");
        long inDrive = createJob(companyA, jobIn(ended));
        change(ended, "cancel");
        assertThat(call("PUT", draft, companyA, jobIn(ended)).status()).isEqualTo(409);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM jobs WHERE drive_id IS NOT NULL", Integer.class)).isEqualTo(1);

        Reply publish = call("PATCH", "/company/jobs/" + inDrive + "/publish", companyA, null);
        assertThat(publish.status()).isEqualTo(400);
        assertThat(publish.body().get("errors").get("driveId").asString()).contains("cancelled");
        assertThat(call("PUT", "/company/jobs/" + inDrive, companyA, job(TODAY.plusDays(5))).status()).isEqualTo(200);
        assertThat(call("PATCH", "/company/jobs/" + inDrive + "/publish", companyA, null).status()).isEqualTo(200);
    }

    // ---------- Applying ----------

    @Test
    void bothDeadlinesMustAllowTheApplicationAndTheirLastDayCounts() {
        saveProfile("POST", 9.0, 2027);
        long id = createDrive("Company A");
        long jobId = publishedJobIn(id);
        String apply = "/jobs/" + jobId + "/apply";

        jdbc.update("UPDATE placement_drives SET registration_deadline = ?", TODAY.minusDays(1));
        Reply closed = call("POST", apply, student, null);
        assertThat(closed.status()).isEqualTo(409);
        assertThat(closed.text("message")).contains("Registration for this placement drive closed on");
        assertThat(call("GET", "/jobs", student, null).body().size()).as("not listed as available").isZero();
        // The reason is still shown on the job and inside the drive.
        JsonNode shown = call("GET", "/jobs/" + jobId, student, null).body().get("eligibility");
        assertThat(shown.get("eligible").asBoolean()).isFalse();
        assertThat(shown.get("reasons").get(0).asString()).contains("Registration for this placement drive closed on");
        assertThat(call("GET", "/drives/" + id, student, null).body().get("jobs").size()).isEqualTo(1);

        jdbc.update("UPDATE placement_drives SET registration_deadline = ?", TODAY);
        jdbc.update("UPDATE jobs SET application_deadline = ?", TODAY.minusDays(1));
        assertThat(call("POST", apply, student, null).status()).as("job deadline").isEqualTo(409);

        jdbc.update("UPDATE jobs SET application_deadline = ?", TODAY);
        assertThat(call("GET", "/jobs", student, null).body().size()).isEqualTo(1);
        change(id, "start");
        assertThat(call("POST", apply, student, null).status()).as("last day, ongoing drive").isEqualTo(201);
    }

    @Test
    void endedDrivesBlockNewApplicationsButKeepExistingOnes() {
        String late = eligibleStudent("late");

        for (String end : List.of("cancel", "complete")) {
            // A new applicant each time, because a selected student cannot apply again.
            String applicant = eligibleStudent("applicant-" + end);
            long id = createDrive("Company A");
            long jobId = publishedJobIn(id);
            change(id, "start");
            long application = id(call("POST", "/jobs/" + jobId + "/apply", applicant, null));
            assertThat(change(id, end).status()).isEqualTo(200);

            Reply refused = call("POST", "/jobs/" + jobId + "/apply", late, null);
            assertThat(refused.status()).as(end).isEqualTo(409);
            assertThat(refused.text("message")).contains(end.equals("cancel") ? "was cancelled" : "is completed");

            // Everyone keeps the existing application, and the company can finish processing it.
            assertThat(call("GET", "/students/me/applications/" + application, applicant, null).status()).isEqualTo(200);
            assertThat(call("GET", "/tpo/applications/" + application, tpo, null).status()).isEqualTo(200);
            String path = "/company/applications/" + application;
            assertThat(call("PATCH", path + "/shortlist", companyA, null).status()).isEqualTo(200);
            assertThat(call("PATCH", path + "/select", companyA, null).text("status")).isEqualTo("SELECTED");
            assertThat(call("GET", "/company/jobs/" + jobId, companyA, null).text("status")).isEqualTo("PUBLISHED");
        }
    }

    @Test
    void standaloneJobsIgnoreDrives() {
        saveProfile("POST", 9.0, 2027);
        change(createDrive("Company A"), "cancel");
        long jobId = publishedJob(companyA);

        assertThat(call("GET", "/jobs", student, null).body().get(0).get("drive").isNull()).isTrue();
        assertThat(call("POST", "/jobs/" + jobId + "/apply", student, null).status()).isEqualTo(201);
    }

    @Test
    void dashboardsCountDrivesForEachRole() {
        change(createDrive("Company A"), "start");
        change(createDrive("Company A"), "cancel");
        createDrive("Company B");

        JsonNode all = call("GET", "/tpo/dashboard", tpo, null).body().get("drives");
        assertThat(all.get("total").asLong()).isEqualTo(3);
        assertThat(all.get("scheduled").asLong()).isEqualTo(1);
        assertThat(all.get("ongoing").asLong()).isEqualTo(1);
        assertThat(all.get("completed").asLong()).isZero();
        assertThat(all.get("cancelled").asLong()).isEqualTo(1);
        assertThat(call("GET", "/company/dashboard", companyB, null).body().get("drives").get("total").asLong()).isEqualTo(1);

        JsonNode mine = call("GET", "/students/me/dashboard", student, null).body();
        assertThat(mine.get("scheduledDrives").asLong()).isEqualTo(1);
        assertThat(mine.get("ongoingDrives").asLong()).isEqualTo(1);
    }

    // ---------- Helpers ----------

    private long id(Reply reply) {
        return reply.body().get("id").asLong();
    }

    private List<String> errors(Map<String, Object> request) {
        Reply reply = call("POST", "/tpo/drives", tpo, request);
        assertThat(reply.status()).isEqualTo(400);
        return new ArrayList<>(reply.body().get("errors").propertyNames());
    }

    private long publishedJobIn(long driveId) {
        long id = createJob(companyA, jobIn(driveId));
        assertThat(call("PATCH", "/company/jobs/" + id + "/publish", companyA, null).status()).isEqualTo(200);
        return id;
    }

    private Map<String, Object> jobIn(long driveId) {
        Map<String, Object> request = new HashMap<>(job(TODAY.plusDays(5)));
        request.put("driveId", driveId);
        return request;
    }

    private Reply change(long id, String action) {
        return call("PATCH", "/tpo/drives/" + id + "/" + action, tpo, null);
    }
}
