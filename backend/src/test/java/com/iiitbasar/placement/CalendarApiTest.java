package com.iiitbasar.placement;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class CalendarApiTest extends RoundTestSupport {

    private static final String STUDENT = "/students/me/calendar";
    private static final String COMPANY = "/company/calendar";
    private static final String TPO = "/tpo/calendar";

    private JsonNode events(String path, String token, LocalDate from, LocalDate to) {
        String filter = path.contains("?") ? "&" : "?";
        Reply reply = call("GET", path + filter + "from=" + from + "&to=" + to, token, null);
        assertThat(reply.status()).as(reply.raw()).isEqualTo(200);
        return reply.body();
    }

    private JsonNode events(String path, String token) {
        return events(path, token, TODAY.minusDays(20), TODAY.plusDays(40));
    }

    /** Such as "INTERVIEW SCHEDULED". */
    private List<String> kinds(String path, String token) {
        List<String> kinds = new ArrayList<>();
        events(path, token).forEach(e -> kinds.add(e.get("type").asString() + " " + e.get("status").asString()));
        return kinds;
    }

    private JsonNode only(String type, JsonNode events) {
        List<JsonNode> found = new ArrayList<>();
        events.forEach(e -> {
            if (e.get("type").asString().equals(type)) {
                found.add(e);
            }
        });
        assertThat(found).as("%s in %s", type, events).hasSize(1);
        return found.getFirst();
    }

    private long interview(String company, long application, Map<String, Object> request) {
        Reply reply = call("POST", "/company/applications/" + application + "/interviews", company, request);
        assertThat(reply.status()).as(reply.raw()).isEqualTo(201);
        return reply.body().get("id").asLong();
    }

    /** One published job of company A, and the student is shortlisted for it. */
    private long shortlistedStudent() {
        saveProfile("POST", 9.0, 2027);
        jobId = publishedJob(companyA);
        return shortlisted(student);
    }

    @Test
    void everyViewerSeesTheSameRecordsInTheirOwnWay() {
        long application = shortlistedStudent();
        long drive = createDrive("Company A");
        interview(companyA, application, offline("HR"));
        // The API does not allow both ways of recruiting for one job, so this one is added in SQL.
        long round = jdbc.queryForObject("""
            INSERT INTO recruitment_rounds (job_id, sequence_number, type, name, mandatory, status, scheduled_at)
            VALUES (?, 1, 'APTITUDE', 'Aptitude', FALSE, 'PLANNED', ?) RETURNING id""",
            Long.class, jobId, TODAY.plusDays(3).atTime(10, 0));
        long free = createSlot(TODAY.plusDays(20), "09:00", "17:00");
        long blocked = createSlot(TODAY.plusDays(21), "09:00", "17:00");
        assertThat(call("PATCH", "/tpo/slots/" + blocked + "/block", tpo, Map.of("reason", "Exams")).status()).isEqualTo(200);
        long asked = createSlot(TODAY.plusDays(22), "09:00", "17:00");
        long request = pendingRequest(companyB, asked);
        // This also cancels the interview.
        decide(application, "select");
        assertThat(call("POST", "/company/applications/" + application + "/offers", companyA, OfferTestSupport.terms())
            .status()).isEqualTo(201);

        assertThat(kinds(STUDENT, student)).containsExactlyInAnyOrder(
            "JOB_DEADLINE APPLIED", "DRIVE SCHEDULED", "INTERVIEW CANCELLED", "OFFER_DEADLINE RELEASED");
        assertThat(kinds(COMPANY, companyA)).containsExactlyInAnyOrder("JOB_DEADLINE PUBLISHED", "DRIVE SCHEDULED",
            "ROUND PLANNED", "INTERVIEW CANCELLED", "OFFER_DEADLINE RELEASED", "SLOT AVAILABLE");
        assertThat(kinds(COMPANY, companyB)).containsExactlyInAnyOrder("SLOT AVAILABLE", "BOOKING_REQUEST PENDING");
        // The booked slot is the drive, and the reserved one is the request.
        assertThat(kinds(TPO, tpo)).containsExactlyInAnyOrder("JOB_DEADLINE PUBLISHED", "DRIVE SCHEDULED",
            "ROUND PLANNED", "INTERVIEW CANCELLED", "OFFER_DEADLINE RELEASED", "SLOT AVAILABLE", "SLOT BLOCKED",
            "BOOKING_REQUEST PENDING");
        assertThat(kinds(TPO + "?companyId=" + companyId("Company B"), tpo)).containsExactly("BOOKING_REQUEST PENDING");

        JsonNode all = events(TPO, tpo);
        assertThat(only("DRIVE", all).get("id").asLong()).isEqualTo(drive);
        assertThat(only("ROUND", all).get("id").asLong()).isEqualTo(round);
        assertThat(only("BOOKING_REQUEST", all).get("id").asLong()).isEqualTo(request);
        assertThat(only("SLOT", events(COMPANY, companyB)).get("id").asLong()).isEqualTo(free);
        JsonNode deadline = only("JOB_DEADLINE", all);
        assertThat(deadline.get("allDay").asBoolean()).isTrue();
        assertThat(deadline.get("startAt").asString()).isEqualTo(TODAY.plusDays(5) + "T00:00:00");
        JsonNode interview = only("INTERVIEW", events(STUDENT, student));
        assertThat(interview.get("startAt").asString()).isEqualTo(TODAY.plusDays(3) + "T10:30:00");
        assertThat(interview.get("place").asString()).isEqualTo("Room 12");
        assertThat(interview.get("applicationId").asLong()).isEqualTo(application);
        assertThat(only("INTERVIEW", events(COMPANY, companyA)).get("studentName").asString()).isEqualTo("Test User");
    }

    @Test
    void anotherStudentAndCompanySeeNothingPrivate() {
        long application = shortlistedStudent();
        interview(companyA, application, online("HR"));
        String other = eligibleStudent("other");
        assertThat(kinds(STUDENT, other)).containsExactly("JOB_DEADLINE OPEN");
        assertThat(kinds(COMPANY, companyB)).isEmpty();
        // The notes of the TPO and the link of an interview are for others.
        createSlot(TODAY.plusDays(20), "09:00", "17:00");
        jdbc.update("UPDATE drive_slots SET notes = 'secret note'");
        assertThat(events(COMPANY, companyB).toString()).doesNotContain("secret note");
        assertThat(events(STUDENT, student).toString()).doesNotContain("meet.example.com").doesNotContain("studentId");
    }

    /** What a student may know about a round is decided by the round's own page. The calendar must not say more. */
    @Test
    void roundsNeverRevealAResult() {
        long application = shortlistedStudent();
        long round = addRound("APTITUDE", "Aptitude", true);
        long later = addRound("CODING", "Coding", true);
        assertThat(kinds(STUDENT, student)).contains("ROUND PLANNED", "ROUND PLANNED");
        String notInvited = eligibleStudent("notinvited");
        apply(notInvited);
        assertThat(open(round).status()).isEqualTo(200);
        assertThat(kinds(STUDENT, student)).contains("ROUND OPEN", "ROUND PLANNED");
        assertThat(kinds(STUDENT, notInvited)).containsExactlyInAnyOrder("JOB_DEADLINE APPLIED", "ROUND PLANNED");
        letStart(round);
        save(round, application, "FAILED");
        assertThat(events(STUDENT, student).toString()).doesNotContain("FAILED");
        assertThat(publish(round).status()).isEqualTo(200);
        // The application has ended, so the next round is not theirs any more.
        assertThat(events(STUDENT, student).toString()).doesNotContain("FAILED").doesNotContain("Coding");
        assertThat(kinds(STUDENT, student)).contains("ROUND PUBLISHED");
        assertThat(later).isPositive();
    }

    @Test
    void anInterviewReplacesItsRound() {
        long application = shortlistedStudent();
        long round = addRound("HR_INTERVIEW", "HR", true);
        open(round);
        assertThat(kinds(STUDENT, student)).contains("ROUND OPEN");
        Map<String, Object> request = online("HR");
        request.put("roundId", round);
        interview(companyA, application, request);
        assertThat(kinds(STUDENT, student)).contains("INTERVIEW SCHEDULED").doesNotContain("ROUND OPEN");
    }

    @Test
    void cancelledAndMovedRecordsAreShownAsTheyAreNow() {
        long application = shortlistedStudent();
        long id = interview(companyA, application, online("HR"));
        Map<String, Object> moved = online("HR");
        moved.put("scheduledAt", TODAY.plusDays(4) + "T15:00");
        assertThat(call("PUT", "/company/interviews/" + id, companyA, moved).status()).isEqualTo(200);
        assertThat(only("INTERVIEW", events(STUDENT, student)).get("startAt").asString())
            .isEqualTo(TODAY.plusDays(4) + "T15:00:00");
        assertThat(call("PATCH", "/company/interviews/" + id + "/cancel", companyA, null).status()).isEqualTo(200);
        assertThat(kinds(STUDENT, student)).contains("INTERVIEW CANCELLED");

        // Only somebody who takes part sees that a drive was cancelled.
        long drive = createDrive("Company A");
        jdbc.update("UPDATE jobs SET drive_id = ? WHERE id = ?", drive, jobId);
        String other = eligibleStudent("other");
        assertThat(kinds(STUDENT, other)).contains("DRIVE SCHEDULED");
        assertThat(call("PATCH", "/tpo/drives/" + drive + "/cancel", tpo, null).status()).isEqualTo(200);
        assertThat(kinds(STUDENT, student)).contains("DRIVE CANCELLED");
        assertThat(kinds(STUDENT, other)).isEmpty();
        assertThat(kinds(COMPANY, companyA)).contains("DRIVE CANCELLED", "JOB_DEADLINE CLOSED");
    }

    @Test
    void onlyTheRequestedDaysAreRead() {
        long application = shortlistedStudent();
        interview(companyA, application, online("HR"));
        assertThat(events(STUDENT, student, TODAY.plusDays(3), TODAY.plusDays(3)).size()).isEqualTo(1);
        assertThat(events(STUDENT, student, TODAY.plusDays(4), TODAY.plusDays(4)).size()).isZero();
        String day = "from=" + TODAY;
        for (String query : List.of("", "?" + day, "?" + day + "&to=" + TODAY.minusDays(1),
                "?" + day + "&to=" + TODAY.plusDays(62), "?" + day + "&to=tomorrow")) {
            assertThat(call("GET", STUDENT + query, student, null).status()).as(query).isEqualTo(400);
        }
        assertThat(call("GET", STUDENT + "?" + day + "&to=" + TODAY.plusDays(61), student, null).status()).isEqualTo(200);
    }

    @Test
    void overlappingEntriesAreMarked() {
        long first = shortlistedStudent();
        interview(companyA, first, offline("HR"));
        jobId = publishedJob(companyB);
        long second = apply(student);
        assertThat(call("PATCH", "/company/applications/" + second + "/shortlist", companyB, null).status()).isEqualTo(200);
        // Two interviews cannot overlap (InterviewOverlapApiTest), but a test of another company can.
        long round = jdbc.queryForObject("""
            INSERT INTO recruitment_rounds (job_id, sequence_number, type, name, mandatory, status, scheduled_at, opened_at)
            VALUES (?, 1, 'APTITUDE', 'Aptitude', TRUE, 'OPEN', ?, now()) RETURNING id""",
            Long.class, jobId, TODAY.plusDays(3).atTime(11, 29));
        jdbc.update("INSERT INTO round_results (round_id, application_id, status, version) VALUES (?, ?, 'PENDING', 0)",
            round, second);

        assertThat(events(STUDENT, student).toString())
            .contains("Overlaps with Aptitude at Company B, 11:29 am").contains("Overlaps with HR at Company A, 10:30 am");
        // A company must not learn where else a student is invited.
        assertThat(events(COMPANY, companyB).toString()).doesNotContain("Overlaps").doesNotContain("Company A");

        // The calendar uses the real end of the interview.
        jdbc.update("UPDATE interviews SET duration_minutes = 45");
        assertThat(only("INTERVIEW", events(STUDENT, student)).get("endAt").asString())
            .isEqualTo(TODAY.plusDays(3) + "T11:15:00");
        assertThat(events(STUDENT, student).toString()).doesNotContain("Overlaps");

        // The same room at the same time, for two students.
        jobId = jdbc.queryForObject("SELECT job_id FROM applications WHERE id = ?", Long.class, first);
        interview(companyA, shortlisted(eligibleStudent("two")), offline("HR"));
        assertThat(events(COMPANY, companyA).toString()).contains("Same time and place as HR at Company A (Test User)");
    }

    @Test
    void everyRoleReadsOnlyItsOwnCalendar() {
        String days = "?from=" + TODAY + "&to=" + TODAY;
        assertThat(call("GET", TPO + days, null, null).status()).isEqualTo(401);
        for (String token : List.of(student, companyA)) {
            assertThat(call("GET", TPO + days, token, null).status()).isEqualTo(403);
        }
        assertThat(call("GET", COMPANY + days, student, null).status()).isEqualTo(403);
        assertThat(call("GET", STUDENT + days, companyA, null).status()).isEqualTo(403);
        assertThat(call("POST", TPO + days, tpo, Map.of()).status()).isEqualTo(403);
        // Without a profile there is only what everybody can see.
        assertThat(events(STUDENT, student).size()).isZero();
    }
}
