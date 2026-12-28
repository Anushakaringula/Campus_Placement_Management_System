package com.iiitbasar.placement;

import com.iiitbasar.placement.dto.InterviewRequest;
import com.iiitbasar.placement.enums.InterviewMode;
import com.iiitbasar.placement.service.ApplicationService;
import com.iiitbasar.placement.service.InterviewService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Interview changes and application status changes at the same time. */
class InterviewConcurrencyTest extends ConcurrencyTestSupport {

    @Autowired
    private InterviewService interviewService;

    @Autowired
    private ApplicationService applicationService;

    private long applicationId;
    private long companyUser;
    private long studentUser;

    @BeforeEach
    void shortlistTheStudent() {
        saveProfile("POST", 9.0, 2027);
        applicationId = call("POST", "/jobs/" + publishedJob(companyA) + "/apply", student, null).body().get("id").asLong();
        assertThat(application("shortlist").status()).isEqualTo(200);
        companyUser = userId("a@example.com");
        studentUser = userId("student@example.com");
    }

    @Test
    void schedulingWaitsForAWithdrawalInProgressAndIsThenRefused() {
        Reply schedule = whileHolding(
            () -> applicationService.withdraw(studentUser, applicationId),
            () -> schedule("HR Round"));

        assertThat(schedule.status()).isEqualTo(409);
        assertThat(count("status IS NOT NULL")).isZero();
    }

    @Test
    void withdrawalWaitsForSchedulingInProgressAndCancelsTheNewInterview() {
        Reply withdraw = whileHolding(
            () -> interviewService.schedule(companyUser, applicationId, request("HR Round")),
            this::withdraw);

        assertThat(withdraw.text("status")).isEqualTo("WITHDRAWN");
        assertThat(count("status = 'CANCELLED'")).isEqualTo(1);
        assertThat(count("status = 'SCHEDULED'")).isZero();
    }

    @Test
    void schedulingWaitsForASelectionInProgressAndIsThenRefused() {
        Reply schedule = whileHolding(
            () -> applicationService.select(companyUser, applicationId),
            () -> schedule("Extra Round"));

        assertThat(schedule.status()).isEqualTo(409);
        assertThat(count("status IS NOT NULL")).isZero();
    }

    @Test
    void completingWaitsForAWithdrawalInProgressAndIsThenRefused() {
        long id = startedInterview();

        Reply complete = whileHolding(
            () -> applicationService.withdraw(studentUser, applicationId),
            () -> interview(id, "complete"));

        assertThat(complete.status()).isEqualTo(409);
        assertThat(count("status = 'CANCELLED'")).isEqualTo(1);
    }

    @Test
    void withdrawalWaitsForACompletionInProgressAndKeepsIt() {
        long id = startedInterview();

        Reply withdraw = whileHolding(
            () -> interviewService.complete(companyUser, id, "Good"),
            this::withdraw);

        assertThat(withdraw.status()).isEqualTo(200);
        assertThat(count("status = 'COMPLETED' AND feedback = 'Good'")).isEqualTo(1);
    }

    @Test
    void reschedulingWaitsForACancellationInProgressAndIsThenRefused() {
        long id = startedInterview();

        Reply move = whileHolding(
            () -> interviewService.cancel(companyUser, id),
            () -> call("PUT", "/company/interviews/" + id, companyA, online("Round")));

        assertThat(move.status()).isEqualTo(409);
        assertThat(count("status = 'CANCELLED'")).isEqualTo(1);
    }

    @Test
    void simultaneousRequestsScheduleARoundOnlyOnce() throws Exception {
        String[] names = {"HR Round", "hr round", " HR  Round ", "Hr Round"};

        List<Integer> statuses = race(8, i -> () -> schedule(names[i % names.length]).status());

        assertThat(statuses).containsOnlyOnce(201);
        assertThat(statuses.stream().filter(status -> status == 409)).hasSize(7);
        assertThat(count("status = 'SCHEDULED'")).isEqualTo(1);
    }

    @Test
    void completingAndCancellingHaveExactlyOneWinner() throws Exception {
        long id = startedInterview();
        String[][] actions = {{"complete", "COMPLETED"}, {"cancel", "CANCELLED"}};

        for (int round = 0; round < 10; round++) {
            jdbc.update("UPDATE interviews SET status = 'SCHEDULED'");

            List<Integer> statuses = race(2, i -> () -> interview(id, actions[i][0]).status());

            assertThat(statuses).containsExactlyInAnyOrder(200, 409);
            assertThat(count("status = '" + actions[statuses.indexOf(200)][1] + "'")).isEqualTo(1);
        }
    }

    /** Whatever the order, a final application never keeps a scheduled interview, and nothing deadlocks. */
    @Test
    void mixedChangesNeverLeaveAScheduledInterviewOnAFinalApplication() throws Exception {
        for (int round = 0; round < 15; round++) {
            jdbc.update("DELETE FROM interviews");
            jdbc.update("UPDATE applications SET status = 'SHORTLISTED'");
            long id = startedInterview();

            List<Integer> statuses = race(6, i -> () -> switch (i) {
                case 0 -> application("select").status();
                case 1 -> withdraw().status();
                case 2 -> schedule("Extra Round").status();
                case 3 -> interview(id, "complete").status();
                case 4 -> interview(id, "cancel").status();
                default -> call("PUT", "/company/interviews/" + id, companyA, online("Renamed")).status();
            });

            assertThat(statuses).allMatch(status -> List.of(200, 201, 409).contains(status), "200, 201 or 409");
            assertThat(statuses.subList(0, 2)).containsExactlyInAnyOrder(200, 409);
            assertThat(count("status = 'SCHEDULED'")).isZero();
        }
    }

    // ---------- Helpers ----------

    private InterviewRequest request(String roundName) {
        return new InterviewRequest(roundName, TODAY.plusDays(3).atTime(10, 30), 60, InterviewMode.OFFLINE, "Room 12", null);
    }

    private long startedInterview() {
        long id = schedule("Round").body().get("id").asLong();
        startNow(id);
        return id;
    }

    private Reply schedule(String roundName) {
        return call("POST", "/company/applications/" + applicationId + "/interviews", companyA, online(roundName));
    }

    private Reply interview(long id, String action) {
        return call("PATCH", "/company/interviews/" + id + "/" + action, companyA, Map.of());
    }

    private Reply application(String action) {
        return call("PATCH", "/company/applications/" + applicationId + "/" + action, companyA, null);
    }

    private Reply withdraw() {
        return call("PATCH", "/students/me/applications/" + applicationId + "/withdraw", student, null);
    }

    private int count(String condition) {
        return jdbc.queryForObject("SELECT count(*) FROM interviews WHERE " + condition, Integer.class);
    }
}
