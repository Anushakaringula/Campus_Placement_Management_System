package com.iiitbasar.placement;

import com.iiitbasar.placement.dto.CancelRoundRequest;
import com.iiitbasar.placement.dto.CorrectResultRequest;
import com.iiitbasar.placement.dto.RoundResultsRequest;
import com.iiitbasar.placement.enums.RoundResultStatus;
import com.iiitbasar.placement.service.ApplicationService;
import com.iiitbasar.placement.service.RoundCorrectionService;
import com.iiitbasar.placement.service.RoundService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Results, publication, withdrawals and decisions at the same time. */
class RoundConcurrencyTest extends RoundTestSupport {

    @Autowired
    private RoundService roundService;

    @Autowired
    private RoundCorrectionService correctionService;

    @Autowired
    private ApplicationService applicationService;

    private long companyUser;
    private long studentUser;
    private long round;
    private long application;

    @BeforeEach
    void planARound() {
        saveProfile("POST", 9.0, 2027);
        jobId = publishedJob(companyA);
        companyUser = userId("a@example.com");
        studentUser = userId("student@example.com");
        round = addRound("APTITUDE", "Aptitude", true);
        application = shortlisted(student);
    }

    private void start() {
        assertThat(open(round).status()).isEqualTo(200);
        letStart(round);
    }

    @Test
    void savingWaitsForAPublicationInProgressAndIsThenRefused() {
        start();
        save(round, application, "PASSED");
        Reply late = whileHolding(
            () -> roundService.publish(companyUser, jobId, round),
            () -> save(round, List.of(item(application, "FAILED", 1, null))));
        assertThat(late.status()).isEqualTo(409);
        assertThat(resultStatus()).isEqualTo("PASSED");
    }

    @Test
    void publishingWaitsForASaveInProgressAndIncludesIt() {
        start();
        Reply published = whileHolding(
            () -> roundService.saveResults(companyUser, jobId, round, new RoundResultsRequest(List.of(
                new RoundResultsRequest.Item(application, RoundResultStatus.FAILED, null, 0)))),
            () -> publish(round));
        assertThat(published.status()).isEqualTo(200);
        assertThat(applicationStatus(application)).isEqualTo("REJECTED");
    }

    @Test
    void withdrawingWaitsForAPublicationInProgress() {
        start();
        save(round, application, "FAILED");
        Reply withdrawal = whileHolding(
            () -> roundService.publish(companyUser, jobId, round), () -> withdraw(student, application));
        assertThat(withdrawal.status()).isEqualTo(409);
        assertThat(applicationStatus(application)).isEqualTo("REJECTED");
    }

    @Test
    void publishingWaitsForAWithdrawalInProgressAndLeavesItAlone() {
        start();
        save(round, application, "FAILED");
        Reply published = whileHolding(
            () -> applicationService.withdraw(studentUser, application), () -> publish(round));
        assertThat(published.status()).isEqualTo(200);
        assertThat(applicationStatus(application)).isEqualTo("WITHDRAWN");
        assertThat(notifications("ROUND_RESULT_PUBLISHED")).isEmpty();
    }

    @Test
    void selectingWaitsForThePublicationThatAllowsIt() {
        start();
        save(round, application, "PASSED");
        Reply selected = whileHolding(
            () -> roundService.publish(companyUser, jobId, round), () -> decide(application, "select"));
        assertThat(selected.status()).isEqualTo(200);
    }

    @Test
    void anApplicantShortlistedWhileARoundIsOpeningStillTakesPart() {
        long late = apply(eligibleStudent("late"));
        Reply reply = whileHolding(
            () -> roundService.open(companyUser, jobId, round), () -> decide(late, "shortlist"));
        assertThat(reply.status()).isEqualTo(200);
        assertThat(candidates(round)).hasSize(2);
    }

    @Test
    void openingAndPublishingHappenOnce() throws Exception {
        List<Integer> opened = race(8, i -> () -> open(round).status());
        assertThat(opened).containsOnlyOnce(200);
        assertThat(number("SELECT count(*) FROM round_results")).isEqualTo(1);
        assertThat(notifications("ROUND_OPENED")).hasSize(1);

        letStart(round);
        save(round, application, "PASSED");
        List<Integer> published = race(8, i -> () -> publish(round).status());
        assertThat(published).containsOnlyOnce(200);
        assertThat(notifications("ROUND_RESULT_PUBLISHED")).hasSize(1);
    }

    @Test
    void ofSeveralSavesFromTheSamePageOneWins() throws Exception {
        start();
        String[] statuses = {"PASSED", "FAILED", "ABSENT", "PRESENT"};
        List<Integer> replies = race(8, i -> () ->
            save(round, List.of(item(application, statuses[i % 4], 0, null))).status());
        assertThat(replies).containsOnlyOnce(200);
        assertThat(replies.stream().filter(status -> status == 409)).hasSize(7);
        assertThat(resultStatus()).isEqualTo(statuses[replies.indexOf(200) % 4]);
    }

    @Test
    void roundsAddedAtTheSameTimeGetDifferentNumbers() throws Exception {
        List<Integer> replies = race(8, i -> () ->
            call("POST", rounds(), companyA, round("CUSTOM", "Extra " + i, false)).status());
        assertThat(replies).allMatch(status -> status == 201);
        assertThat(number("SELECT count(DISTINCT sequence_number) FROM recruitment_rounds")).isEqualTo(9);
        assertThat(number("SELECT max(sequence_number) FROM recruitment_rounds")).isEqualTo(9);
    }

    // ---------- Cancelling, correcting and selecting several ----------

    @Test
    void publishingWaitsForACancellationInProgressAndIsThenRefused() {
        start();
        save(round, application, "FAILED");
        Reply late = whileHolding(
            () -> roundService.cancel(companyUser, jobId, round, new CancelRoundRequest("Power cut", null)),
            () -> publish(round));
        assertThat(late.status()).isEqualTo(409);
        assertThat(applicationStatus(application)).isEqualTo("SHORTLISTED");
    }

    @Test
    void cancellingHappensOnceAndMakesOneReplacement() throws Exception {
        start();
        List<Integer> replies = race(8, i -> () -> cancel(round, Map.of("reason", "Power cut")).status());
        assertThat(replies).containsOnlyOnce(200);
        assertThat(number("SELECT count(*) FROM recruitment_rounds")).isEqualTo(2);
        assertThat(notifications("ROUND_CANCELLED")).hasSize(1);
    }

    @Test
    void anApplicantShortlistedDuringACancellationJoinsNoCancelledRound() {
        start();
        long late = apply(eligibleStudent("late"));
        Reply reply = whileHolding(
            () -> roundService.cancel(companyUser, jobId, round, new CancelRoundRequest("Power cut", null)),
            () -> decide(late, "shortlist"));
        assertThat(reply.status()).isEqualTo(200);
        assertThat(candidates(round)).hasSize(1);
    }

    @Test
    void selectingWaitsForACorrectionInProgressAndIsThenRefused() {
        finish(round, "PASSED", application);
        for (boolean many : new boolean[]{false, true}) {
            int version = candidate(round, application).get("version").asInt();
            Reply selected = whileHolding(
                () -> correctionService.correct(companyUser, jobId, round, application,
                    new CorrectResultRequest(RoundResultStatus.FAILED, REASON, version)),
                () -> many ? selectMany(application) : decide(application, "select"));
            assertThat(selected.status()).isEqualTo(409);
            assertThat(applicationStatus(application)).isEqualTo("REJECTED");
            assertThat(correct(round, application, "PASSED").status()).isEqualTo(200);
        }
    }

    @Test
    void aCorrectionWaitsForASelectionInProgressAndIsThenRefused() {
        finish(round, "PASSED", application);
        Reply corrected = whileHolding(
            () -> applicationService.selectMany(companyUser, jobId, Set.of(application)),
            () -> correct(round, application, "FAILED", 1));
        assertThat(corrected.status()).isEqualTo(409);
        assertThat(applicationStatus(application)).isEqualTo("SELECTED");
        assertThat(resultStatus()).isEqualTo("PASSED");
    }

    @Test
    void ofSeveralCorrectionsFromTheSamePageOneWins() throws Exception {
        finish(round, "PASSED", application);
        List<Integer> replies = race(8, i -> () ->
            correct(round, application, i % 2 == 0 ? "FAILED" : "ABSENT", 1).status());
        assertThat(replies).containsOnlyOnce(200);
        assertThat(number("SELECT count(*) FROM result_corrections")).isEqualTo(1);
        assertThat(notifications("ROUND_RESULT_CORRECTED")).hasSize(1);
    }

    /** The lists are in opposite orders, which would deadlock without a fixed lock order. */
    @Test
    void overlappingSelectionsDoNotDeadlock() throws Exception {
        long two = shortlisted(eligibleStudent("two"));
        long three = shortlisted(eligibleStudent("three"));
        finish(round, "PASSED", application, two, three);
        List<Integer> replies = race(8, i -> () -> (i % 2 == 0
            ? selectMany(application, two, three) : selectMany(three, two, application)).status());
        assertThat(replies).containsOnlyOnce(200);
        assertThat(replies.stream().filter(status -> status == 409)).hasSize(7);
        assertThat(number("SELECT count(*) FROM applications WHERE status = 'SELECTED'")).isEqualTo(3);
        assertThat(notifications("APPLICATION_SELECTED")).hasSize(3);
    }

    /** Whatever the order: no deadlock, and nobody is selected without a published pass. */
    @Test
    void mixedChangesKeepTheRules() throws Exception {
        start();
        for (int i = 0; i < 12; i++) {
            jdbc.update("UPDATE applications SET status = 'SHORTLISTED'");
            jdbc.update("UPDATE round_results SET status = 'PENDING', version = 0");
            jdbc.update("UPDATE recruitment_rounds SET status = 'OPEN', published_at = NULL");
            String result = i % 2 == 0 ? "PASSED" : "FAILED";

            List<Integer> replies = race(5, n -> () -> switch (n) {
                case 0 -> save(round, List.of(item(application, result, 0, null))).status();
                case 1 -> publish(round).status();
                case 2 -> withdraw(student, application).status();
                case 3 -> decide(application, "select").status();
                default -> decide(application, "reject").status();
            });

            assertThat(replies).allMatch(status -> status == 200 || status == 409);
            if (applicationStatus(application).equals("SELECTED")) {
                assertThat(number("""
                    SELECT count(*) FROM round_results x JOIN recruitment_rounds r ON r.id = x.round_id
                    WHERE x.status = 'PASSED' AND r.status = 'PUBLISHED'""")).isEqualTo(1);
            }
        }
    }

    private String resultStatus() {
        return jdbc.queryForObject("SELECT status FROM round_results WHERE application_id = ?", String.class, application);
    }
}
