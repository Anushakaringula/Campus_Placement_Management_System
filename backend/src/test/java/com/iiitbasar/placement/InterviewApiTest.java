package com.iiitbasar.placement;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Scheduling, lifecycle, access and privacy of interviews, and their link to application statuses. */
class InterviewApiTest extends ApiTestSupport {

    private long applicationId;

    @BeforeEach
    void shortlistTheStudent() {
        saveProfile("POST", 9.0, 2027);
        applicationId = apply(student, publishedJob(companyA));
        setStatus(applicationId, "shortlist");
    }

    // ---------- Scheduling ----------

    @Test
    void companySchedulesSeveralRoundsForAShortlistedApplicant() {
        Map<String, Object> request = online("  Technical   Round 1 ");
        request.putAll(Map.of("status", "COMPLETED", "feedback", "sneaky"));
        Reply created = schedule(request);

        assertThat(created.status()).isEqualTo(201);
        assertThat(created.text("roundName")).isEqualTo("Technical Round 1");
        assertThat(created.text("status")).as("client status is ignored").isEqualTo("SCHEDULED");
        assertThat(created.body().get("feedback").isNull()).isTrue();
        assertThat(created.text("studentName")).isEqualTo("Test User");
        assertThat(created.text("jobTitle")).isEqualTo("Software Engineer");
        assertThat(created.text("scheduledAt")).isEqualTo(TODAY.plusDays(3) + "T10:30:00");
        assertThat(created.body().get("started").asBoolean()).isFalse();

        assertThat(schedule(online("Technical Round 2")).status()).isEqualTo(201);
        assertThat(schedule(offline("HR Round")).status()).isEqualTo(201);
        assertThat(call("GET", "/company/applications/" + applicationId + "/interviews", companyA, null).body().size())
            .isEqualTo(3);
        assertThat(call("GET", "/company/interviews", companyA, null).body().size()).isEqualTo(3);
        assertThat(statusOfApplication()).as("scheduling does not decide anything").isEqualTo("SHORTLISTED");
    }

    @Test
    void theSameRoundCannotBeScheduledTwiceAtOnce() {
        long first = id(schedule(online("Technical Round 1")));
        Reply duplicate = schedule(offline(" technical  ROUND 1"));
        assertThat(duplicate.status()).isEqualTo(409);
        assertThat(duplicate.text("message")).contains("already scheduled");

        long second = id(schedule(online("HR Round")));
        assertThat(call("PUT", path(second), companyA, online("TECHNICAL round 1")).status()).as("rename").isEqualTo(409);
        assertThat(call("PUT", path(first), companyA, online("technical round 1")).status()).as("itself").isEqualTo(200);

        call("PATCH", path(first) + "/cancel", companyA, null);
        assertThat(schedule(online("Technical Round 1")).status()).as("after cancelling").isEqualTo(201);

        // The rule is per application.
        String other = eligibleStudent("other");
        long otherApplication = apply(other, publishedJob(companyA));
        setStatus(otherApplication, "shortlist");
        assertThat(call("POST", "/company/applications/" + otherApplication + "/interviews", companyA,
            online("HR Round")).status()).isEqualTo(201);
    }

    @Test
    void onlyShortlistedApplicationsCanGetInterviews() {
        for (String status : List.of("APPLIED", "SELECTED", "REJECTED", "WITHDRAWN")) {
            jdbc.update("UPDATE applications SET status = ?", status);
            Reply reply = schedule(online("Round"));
            assertThat(reply.status()).as(status).isEqualTo(409);
            assertThat(reply.text("message")).contains("only for shortlisted");
        }
        assertThat(call("POST", "/company/applications/999999/interviews", companyA, online("Round")).status())
            .isEqualTo(404);
    }

    @Test
    void timeModeVenueAndLinkAreValidated() {
        assertThat(errors(Map.of())).containsExactlyInAnyOrder("roundName", "scheduledAt", "mode");
        assertThat(errors(with(online(" "), "scheduledAt", now().plusDays(1).toString()))).containsExactly("roundName");
        assertThat(errors(online("x".repeat(101)))).containsExactly("roundName");
        assertThat(errors(with(online("R"), "scheduledAt", now().minusMinutes(1).toString()))).containsExactly("scheduledAt");
        // The seconds are dropped, so the current minute is not in the future.
        assertThat(errors(with(online("R"), "scheduledAt", now().toString()))).containsExactly("scheduledAt");

        assertThat(errors(with(online("R"), "meetingLink", " "))).containsExactly("meetingLink");
        for (String link : List.of("meet.example.com/a", "javascript:alert(1)", "ftp://example.com", "https://", "http:// x",
                "https://example.com/" + "x".repeat(490))) {
            assertThat(errors(with(online("R"), "meetingLink", link))).as(link).containsExactly("meetingLink");
        }
        assertThat(errors(with(online("R"), "venue", "Room 1"))).containsExactly("venue");
        assertThat(errors(with(offline("R"), "venue", " "))).containsExactly("venue");
        assertThat(errors(with(offline("R"), "venue", "x".repeat(256)))).containsExactly("venue");
        assertThat(errors(with(offline("R"), "meetingLink", "https://example.com"))).containsExactly("meetingLink");

        for (Map<String, Object> malformed : List.of(
                with(online("R"), "mode", "HYBRID"), with(online("R"), "scheduledAt", "2027-02-31T10:00"))) {
            assertThat(schedule(malformed).status()).isEqualTo(400);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM interviews", Integer.class)).isZero();
    }

    // ---------- Lifecycle ----------

    @Test
    void aScheduledInterviewCanBeRescheduledAndItsLinkCorrectedAfterItStarts() {
        long id = id(schedule(online("Technical Round 1")));
        Map<String, Object> request = with(offline("Technical Round 1"), "scheduledAt", TODAY.plusDays(9) + "T15:00");
        Reply moved = call("PUT", path(id), companyA, request);
        assertThat(moved.status()).isEqualTo(200);
        assertThat(moved.text("scheduledAt")).isEqualTo(TODAY.plusDays(9) + "T15:00:00");
        assertThat(moved.text("venue")).isEqualTo("Room 12");
        assertThat(moved.body().get("meetingLink").isNull()).isTrue();

        String started = startNow(id);
        Map<String, Object> newLink = with(online("Technical Round 1"), "scheduledAt", started);
        assertThat(call("PUT", path(id), companyA, newLink).status()).as("same time").isEqualTo(200);
        newLink.put("scheduledAt", now().minusHours(3).toString());
        assertThat(call("PUT", path(id), companyA, newLink).status()).as("another past time").isEqualTo(400);
    }

    @Test
    void completingNeedsTheScheduledTimeToHavePassedAndKeepsFeedback() {
        long id = id(schedule(online("Technical Round 1")));
        Reply early = call("PATCH", path(id) + "/complete", companyA, null);
        assertThat(early.status()).isEqualTo(409);
        assertThat(early.text("message")).contains("before its scheduled time");

        startNow(id);
        assertThat(call("GET", path(id), companyA, null).body().get("started").asBoolean()).isTrue();
        assertThat(complete(id, "x".repeat(5001)).status()).isEqualTo(400);
        Reply done = complete(id, "  Strong in SQL ");
        assertThat(done.text("status")).isEqualTo("COMPLETED");
        assertThat(done.text("feedback")).isEqualTo("Strong in SQL");
        assertThat(statusOfApplication()).as("the result stays with the application").isEqualTo("SHORTLISTED");

        // Feedback is optional, with or without a request body.
        long second = id(schedule(online("HR Round")));
        startNow(second);
        assertThat(call("PATCH", path(second) + "/complete", companyA, null).body().get("feedback").isNull()).isTrue();
    }

    @Test
    void completedAndCancelledInterviewsAreFinal() {
        for (String status : List.of("COMPLETED", "CANCELLED")) {
            long id = id(schedule(online("Round " + status)));
            startNow(id);
            jdbc.update("UPDATE interviews SET status = ? WHERE id = ?", status, id);

            assertThat(call("PUT", path(id), companyA, online("New name")).status()).as("edit " + status).isEqualTo(409);
            assertThat(complete(id, "x").status()).as("complete " + status).isEqualTo(409);
            assertThat(call("PATCH", path(id) + "/cancel", companyA, null).status()).as("cancel " + status).isEqualTo(409);
            assertThat(call("GET", path(id), companyA, null).text("status")).isEqualTo(status);
        }
    }

    // ---------- Application status ----------

    @Test
    void finalApplicationStatusesCancelOnlyScheduledInterviews() {
        String[][] endings = {
            {"SELECTED", "/company/applications/%d/select"},
            {"REJECTED", "/company/applications/%d/reject"},
            {"WITHDRAWN", "/students/me/applications/%d/withdraw"},
        };
        // An interview of another application must not be affected.
        String other = eligibleStudent("other");
        long otherApplication = apply(other, publishedJob(companyA));
        setStatus(otherApplication, "shortlist");
        long untouched = id(call("POST", "/company/applications/" + otherApplication + "/interviews", companyA, online("R")));

        for (String[] ending : endings) {
            jdbc.update("DELETE FROM interviews WHERE application_id = ?", applicationId);
            jdbc.update("UPDATE applications SET status = 'SHORTLISTED' WHERE id = ?", applicationId);
            long completed = id(schedule(online("Technical Round 1")));
            startNow(completed);
            complete(completed, "Good");
            long tech = id(schedule(online("Technical Round 2")));
            long hr = id(schedule(offline("HR Round")));

            String token = ending[0].equals("WITHDRAWN") ? student : companyA;
            assertThat(call("PATCH", ending[1].formatted(applicationId), token,
                Map.of("reason", "Not a match")).text("status")).isEqualTo(ending[0]);

            assertThat(statusOf(tech)).as(ending[0]).isEqualTo("CANCELLED");
            assertThat(statusOf(hr)).as(ending[0]).isEqualTo("CANCELLED");
            Reply kept = call("GET", path(completed), companyA, null);
            assertThat(kept.text("status")).as(ending[0]).isEqualTo("COMPLETED");
            assertThat(kept.text("feedback")).isEqualTo("Good");
            assertThat(statusOf(untouched)).isEqualTo("SCHEDULED");
            assertThat(schedule(online("Late round")).status()).as("no new rounds").isEqualTo(409);
        }
    }

    @Test
    void aCandidateCanBeSelectedWithoutAnyInterview() {
        assertThat(call("PATCH", "/company/applications/" + applicationId + "/select", companyA, null).status()).isEqualTo(200);
    }

    @Test
    void interviewsContinueAfterTheJobClosesAndTheDriveEnds() {
        long driveId = createDrive("Company A");
        jdbc.update("UPDATE jobs SET drive_id = ?", driveId);
        long id = id(schedule(online("Technical Round 1")));
        long jobId = jdbc.queryForObject("SELECT job_id FROM applications WHERE id = ?", Long.class, applicationId);

        assertThat(call("PATCH", "/company/jobs/" + jobId + "/close", companyA, null).status()).isEqualTo(200);
        call("PATCH", "/tpo/drives/" + driveId + "/start", tpo, null);
        assertThat(call("PATCH", "/tpo/drives/" + driveId + "/complete", tpo, null).status()).isEqualTo(200);

        assertThat(statusOf(id)).isEqualTo("SCHEDULED");
        assertThat(call("GET", "/students/me/interviews/" + id, student, null).status()).isEqualTo(200);
        assertThat(schedule(online("HR Round")).status()).isEqualTo(201);
        startNow(id);
        assertThat(complete(id, null).status()).isEqualTo(200);
    }

    // ---------- Access and privacy ----------

    @Test
    void anotherCompanyCannotSeeOrChangeInterviews() {
        long id = id(schedule(online("Technical Round 1")));
        startNow(id);
        String nested = "/company/applications/" + applicationId + "/interviews";

        assertThat(call("GET", "/company/interviews", companyB, null).body().size()).isZero();
        assertThat(call("GET", path(id), companyB, null).status()).isEqualTo(404);
        assertThat(call("GET", nested, companyB, null).status()).isEqualTo(404);
        assertThat(call("POST", nested, companyB, online("HR Round")).status()).isEqualTo(404);
        assertThat(call("PUT", path(id), companyB, online("Renamed")).status()).isEqualTo(404);
        assertThat(call("PATCH", path(id) + "/complete", companyB, null).status()).isEqualTo(404);
        Reply foreign = call("PATCH", path(id) + "/cancel", companyB, null);
        assertThat(foreign.status()).isEqualTo(404);
        assertThat(foreign.raw()).as("gives nothing away")
            .isEqualTo(call("PATCH", path(999999) + "/cancel", companyB, null).raw());
        assertThat(statusOf(id)).isEqualTo("SCHEDULED");
    }

    @Test
    void studentsSeeOnlyTheirOwnInterviewsAndNobodyElseSeesFeedback() {
        long id = id(schedule(online("Technical Round 1")));
        startNow(id);
        complete(id, "SECRET-NOTE");
        String other = eligibleStudent("other");

        assertThat(call("GET", "/students/me/interviews", other, null).body().size()).isZero();
        assertThat(call("GET", "/students/me/interviews/" + id, other, null).status()).isEqualTo(404);

        JsonNode mine = call("GET", "/students/me/interviews/" + id, student, null).body();
        assertThat(mine.get("companyName").asString()).isEqualTo("Company A");
        assertThat(mine.get("meetingLink").asString()).isEqualTo("https://meet.example.com/abc");

        String[][] places = {
            {"/students/me/interviews", student}, {"/students/me/interviews/" + id, student},
            {"/students/me/dashboard", student}, {"/students/me/applications", student},
            {"/students/me/applications/" + applicationId, student},
            {"/tpo/interviews", tpo}, {"/tpo/interviews/" + id, tpo}, {"/tpo/applications/" + applicationId, tpo},
        };
        for (String[] place : places) {
            Reply reply = call("GET", place[0], place[1], null);
            assertThat(reply.status()).as(place[0]).isEqualTo(200);
            assertThat(reply.raw()).as(place[0]).doesNotContain("SECRET-NOTE").doesNotContain("feedback");
        }
        assertThat(call("GET", "/tpo/interviews", tpo, null).raw()).doesNotContain("meet.example.com");
        assertThat(call("GET", path(id), companyA, null).text("feedback")).isEqualTo("SECRET-NOTE");
    }

    @Test
    void endpointsRejectWrongRolesAndAnonymousUsers() {
        long id = id(schedule(online("Technical Round 1")));
        String nested = "/company/applications/" + applicationId + "/interviews";
        String mine = "/students/me/interviews";
        String[][] rules = {
            {"POST", nested, "COMPANY"},
            {"GET", nested, "COMPANY"},
            {"GET", "/company/interviews", "COMPANY"},
            {"GET", path(id), "COMPANY"},
            {"PUT", path(id), "COMPANY"},
            {"PATCH", path(id) + "/complete", "COMPANY"},
            {"PATCH", path(id) + "/cancel", "COMPANY"},
            {"GET", mine, "STUDENT"},
            {"GET", mine + "/" + id, "STUDENT"},
            {"GET", "/tpo/interviews", "TPO"},
            {"GET", "/tpo/interviews/" + id, "TPO"},
            // Nobody may write to the read-only paths, or delete.
            {"POST", mine, ""},
            {"PUT", mine + "/" + id, ""},
            {"PATCH", mine + "/" + id + "/cancel", ""},
            {"PUT", "/tpo/interviews/" + id, ""},
            {"PATCH", "/tpo/interviews/" + id + "/complete", ""},
            {"POST", "/company/interviews", ""},
            {"DELETE", path(id), ""},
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

    // ---------- Dashboards ----------

    @Test
    void dashboardsCountInterviewsAndShowTheNearest() {
        JsonNode empty = call("GET", "/students/me/dashboard", student, null).body();
        assertThat(empty.get("upcomingInterviews").asLong()).isZero();
        assertThat(empty.get("nextInterview").isNull()).isTrue();

        long done = id(schedule(online("Technical Round 1")));
        startNow(done);
        complete(done, null);
        schedule(with(online("HR Round"), "scheduledAt", TODAY.plusDays(8) + "T10:00"));
        schedule(with(online("Technical Round 2"), "scheduledAt", TODAY.plusDays(4) + "T10:00"));
        long cancelled = id(schedule(with(online("Extra"), "scheduledAt", TODAY.plusDays(1) + "T10:00")));
        call("PATCH", path(cancelled) + "/cancel", companyA, null);
        long forgotten = id(schedule(online("Forgotten")));
        jdbc.update("UPDATE interviews SET scheduled_at = ? WHERE id = ?", TODAY.minusDays(1).atTime(22, 0), forgotten);
        long today = id(schedule(online("Today")));

        JsonNode mine = call("GET", "/students/me/dashboard", student, null).body();
        assertThat(mine.get("upcomingInterviews").asLong()).isEqualTo(3);
        assertThat(mine.get("nextInterview").get("roundName").asString()).isEqualTo("Today");

        // An interview stays upcoming for its whole day, even after it starts.
        jdbc.update("UPDATE interviews SET scheduled_at = ? WHERE id = ?", TODAY.atStartOfDay(), today);
        mine = call("GET", "/students/me/dashboard", student, null).body();
        assertThat(mine.get("nextInterview").get("roundName").asString()).isEqualTo("Today");
        assertThat(mine.get("nextInterview").get("upcoming").asBoolean()).isTrue();
        assertThat(call("GET", "/students/me/interviews/" + forgotten, student, null).body().get("upcoming").asBoolean())
            .isFalse();

        for (String[] place : new String[][] {{"/company/dashboard", companyA}, {"/tpo/dashboard", tpo}}) {
            JsonNode counts = call("GET", place[0], place[1], null).body().get("interviews");
            assertThat(counts.get("upcoming").asLong()).as(place[0]).isEqualTo(3);
            assertThat(counts.get("completed").asLong()).as(place[0]).isEqualTo(1);
        }
        assertThat(call("GET", "/company/dashboard", companyB, null).body().get("interviews").get("upcoming").asLong())
            .isZero();
    }

    // ---------- Helpers ----------

    private static LocalDateTime now() {
        return LocalDateTime.now(ZoneId.of("Asia/Kolkata"));
    }

    private Map<String, Object> with(Map<String, Object> request, String field, Object value) {
        request.put(field, value);
        return request;
    }

    private long id(Reply reply) {
        assertThat(reply.status()).as(reply.raw()).isEqualTo(201);
        return reply.body().get("id").asLong();
    }

    private String path(long id) {
        return "/company/interviews/" + id;
    }

    private long apply(String token, long jobId) {
        return id(call("POST", "/jobs/" + jobId + "/apply", token, null));
    }

    private void setStatus(long application, String action) {
        assertThat(call("PATCH", "/company/applications/" + application + "/" + action, companyA, null).status()).isEqualTo(200);
    }

    private Reply schedule(Map<String, Object> request) {
        return call("POST", "/company/applications/" + applicationId + "/interviews", companyA, request);
    }

    private Reply complete(long id, String feedback) {
        Map<String, Object> body = new HashMap<>();
        body.put("feedback", feedback);
        return call("PATCH", path(id) + "/complete", companyA, body);
    }

    private List<String> errors(Map<String, Object> request) {
        Reply reply = schedule(request);
        assertThat(reply.status()).isEqualTo(400);
        return new ArrayList<>(reply.body().get("errors").propertyNames());
    }

    private String statusOf(long id) {
        return jdbc.queryForObject("SELECT status FROM interviews WHERE id = ?", String.class, id);
    }

    private String statusOfApplication() {
        return jdbc.queryForObject("SELECT status FROM applications WHERE id = ?", String.class, applicationId);
    }
}
