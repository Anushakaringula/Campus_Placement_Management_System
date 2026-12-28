package com.iiitbasar.placement;

import com.iiitbasar.placement.dto.InterviewRequest;
import com.iiitbasar.placement.enums.InterviewMode;
import com.iiitbasar.placement.service.InterviewService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** One student is shortlisted by two companies, and never gets two interviews at the same time. */
class InterviewOverlapApiTest extends ConcurrencyTestSupport {

    private static final String DAY = TODAY.plusDays(3) + "T";

    @Autowired
    private InterviewService interviewService;

    private long atA;
    private long atB;

    @BeforeEach
    void shortlistTwice() {
        saveProfile("POST", 9.0, 2027);
        atA = shortlisted(student, companyA);
        atB = shortlisted(student, companyB);
    }

    private long shortlisted(String token, String company) {
        long id = call("POST", "/jobs/" + publishedJob(company) + "/apply", token, null).body().get("id").asLong();
        assertThat(call("PATCH", "/company/applications/" + id + "/shortlist", company, null).status()).isEqualTo(200);
        return id;
    }

    private static Map<String, Object> at(String time, Integer minutes) {
        Map<String, Object> request = new HashMap<>(Map.of(
            "roundName", "Round " + time, "scheduledAt", DAY + time, "mode", "OFFLINE", "venue", "Room 12"));
        request.put("durationMinutes", minutes);
        return request;
    }

    private Reply schedule(String company, long application, String time, Integer minutes) {
        return call("POST", "/company/applications/" + application + "/interviews", company, at(time, minutes));
    }

    private long id(Reply reply) {
        assertThat(reply.status()).as(reply.raw()).isEqualTo(201);
        return reply.body().get("id").asLong();
    }

    private int scheduled() {
        return jdbc.queryForObject("SELECT count(*) FROM interviews WHERE status = 'SCHEDULED'", Integer.class);
    }

    @Test
    void overlapsAreRefusedAcrossCompaniesWithoutNamingTheOther() {
        assertThat(schedule(companyA, atA, "10:00", 45).body().get("durationMinutes").asInt()).isEqualTo(45);

        for (String time : List.of("10:00", "10:44", "09:30")) {
            Reply reply = schedule(companyB, atB, time, 45);
            assertThat(reply.status()).as(time).isEqualTo(409);
            assertThat(reply.raw()).contains("already has an interview").doesNotContain("Company A");
        }
        assertThat(schedule(companyA, atA, "10:15", 15).status()).as("the same company").isEqualTo(409);
        assertThat(schedule(companyB, atB, "09:00", 240).status()).as("around it").isEqualTo(409);

        id(schedule(companyB, atB, "10:45", 30));
        id(schedule(companyB, atB, "09:15", 45));
        id(schedule(companyA, shortlisted(eligibleStudent("other"), companyA), "10:00", 45));
    }

    @Test
    void movingAndLongerDurationsAreCheckedToo() {
        id(schedule(companyA, atA, "10:00", 60));
        long id = id(schedule(companyB, atB, "11:00", 60));
        String path = "/company/interviews/" + id;

        assertThat(call("PUT", path, companyB, at("10:59", 60)).status()).isEqualTo(409);
        assertThat(call("PUT", path, companyB, at("09:00", 61)).status()).isEqualTo(409);
        assertThat(call("PUT", path, companyB, at("11:30", 60)).status()).as("over its own old time").isEqualTo(200);
        assertThat(call("PUT", path, companyB, at("09:00", 60)).status()).isEqualTo(200);
    }

    @Test
    void aCancelledOrCompletedInterviewFreesItsTime() {
        long first = id(schedule(companyA, atA, "10:00", null));
        assertThat(call("PATCH", "/company/interviews/" + first + "/cancel", companyA, null).status()).isEqualTo(200);
        id(schedule(companyB, atB, "10:00", null));
        assertThat(call("PATCH", "/students/me/applications/" + atB + "/withdraw", student, null).status()).isEqualTo(200);
        id(schedule(companyA, atA, "10:00", null));
    }

    @Test
    void theDurationIsOptionalAndLimited() {
        Reply created = schedule(companyA, atA, "10:00", null);
        assertThat(created.body().get("durationMinutes").asInt()).isEqualTo(60);
        String path = "/company/interviews/" + id(created);
        assertThat(call("PUT", path, companyA, at("10:00", 90)).body().get("durationMinutes").asInt()).isEqualTo(90);
        // As sent by a website from before durations existed.
        assertThat(call("PUT", path, companyA, at("10:30", null)).body().get("durationMinutes").asInt()).isEqualTo(90);

        for (int minutes : new int[] {14, 481, -60}) {
            assertThat(schedule(companyB, atB, "15:00", minutes).body().get("errors").has("durationMinutes")).isTrue();
        }
        assertThat(call("GET", "/students/me/interviews", student, null).body().get(0).get("durationMinutes").asInt())
            .isEqualTo(90);
    }

    /** Also for SQL that goes around the backend. The copy of the student cannot be wrong. */
    @Test
    void theDatabaseIsTheFinalGuard() {
        id(schedule(companyA, atA, "10:00", 60));
        assertThatThrownBy(() -> jdbc.update("""
            INSERT INTO interviews (application_id, student_id, round_name, scheduled_at, mode, venue, status)
            VALUES (?, 999999, 'Direct', ?, 'OFFLINE', 'Lab', 'SCHEDULED')""", atB, LocalDateTime.parse(DAY + "10:30")))
            .isInstanceOf(DataIntegrityViolationException.class)
            .hasMessageContaining("no_overlapping_interviews");
    }

    // ---------- At the same time ----------

    @Test
    void theSecondCompanyWaitsAndIsThenRefused() {
        long company = userId("a@example.com");
        Reply late = whileHolding(
            () -> interviewService.schedule(company, atA, new InterviewRequest(
                "HR", LocalDateTime.parse(DAY + "10:00"), 60, InterviewMode.OFFLINE, "Room 1", null)),
            () -> schedule(companyB, atB, "10:30", 60));
        assertThat(late.status()).isEqualTo(409);
        assertThat(late.raw()).contains("already has an interview");
        assertThat(scheduled()).isEqualTo(1);
    }

    @Test
    void simultaneousCompaniesGetTheTimeOnce() throws Exception {
        for (int round = 0; round < 10; round++) {
            jdbc.update("DELETE FROM interviews");
            List<Integer> statuses = race(8, i -> () ->
                (i % 2 == 0 ? schedule(companyA, atA, "10:0" + i, 60) : schedule(companyB, atB, "10:0" + i, 60)).status());
            assertThat(statuses).containsOnlyOnce(201);
            assertThat(statuses.stream().filter(status -> status == 409)).hasSize(7);
            assertThat(scheduled()).isEqualTo(1);
        }
    }

    /** Both companies move, cancel and decide at once. Every request is answered, and no lock order leads to a deadlock. */
    @Test
    void mixedChangesOfTwoCompaniesNeverOverlap() throws Exception {
        for (int round = 0; round < 10; round++) {
            jdbc.update("DELETE FROM interviews");
            jdbc.update("UPDATE applications SET status = 'SHORTLISTED'");
            long a = id(schedule(companyA, atA, "09:00", 60));
            long b = id(schedule(companyB, atB, "12:00", 60));

            List<Integer> statuses = race(8, i -> () -> switch (i) {
                case 0 -> call("PUT", "/company/interviews/" + a, companyA, at("10:30", 60)).status();
                case 1 -> call("PUT", "/company/interviews/" + b, companyB, at("10:00", 60)).status();
                case 2 -> schedule(companyA, atA, "10:15", 60).status();
                case 3 -> schedule(companyB, atB, "10:45", 60).status();
                case 4 -> call("PATCH", "/company/interviews/" + a + "/cancel", companyA, null).status();
                case 5 -> call("PATCH", "/company/applications/" + atB + "/select", companyB, null).status();
                case 6 -> call("PATCH", "/students/me/applications/" + atA + "/withdraw", student, null).status();
                default -> schedule(companyB, atB, "09:30", 60).status();
            });

            assertThat(statuses).allMatch(status -> List.of(200, 201, 409).contains(status), "200, 201 or 409");
            assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM interviews x JOIN interviews y ON y.id > x.id
                WHERE x.status = 'SCHEDULED' AND y.status = 'SCHEDULED'
                  AND x.scheduled_at < y.scheduled_at + interval '1 hour'
                  AND y.scheduled_at < x.scheduled_at + interval '1 hour'""", Integer.class)).isZero();
        }
    }
}
