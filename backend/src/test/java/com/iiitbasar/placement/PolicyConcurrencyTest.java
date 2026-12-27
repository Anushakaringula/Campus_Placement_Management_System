package com.iiitbasar.placement;

import com.iiitbasar.placement.dto.ApplicationRequest;
import com.iiitbasar.placement.dto.PolicyRequest;
import com.iiitbasar.placement.enums.PlacedStudentRule;
import com.iiitbasar.placement.enums.PlacementStart;
import com.iiitbasar.placement.service.ApplicationService;
import com.iiitbasar.placement.service.OfferService;
import com.iiitbasar.placement.service.PlacementPolicyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** A policy change next to applications and acceptances, and several acceptances of one student. */
class PolicyConcurrencyTest extends PolicyTestSupport {

    @Autowired
    private PlacementPolicyService policyService;
    @Autowired
    private OfferService offerService;
    @Autowired
    private ApplicationService applicationService;

    private long tpoUser;
    private long studentUser;

    @BeforeEach
    void findUsers() {
        tpoUser = userId("tpo@example.com");
        studentUser = userId("student@example.com");
    }

    private void change(long version, PlacedStudentRule rule, Integer maximum) {
        policyService.update(tpoUser,
            new PolicyRequest(version, PlacementStart.SELECTION, rule, maximum, null, null, true, null));
    }

    @Test
    void ofManyAcceptancesAtOnceOnlyTheAllowedNumberCounts() throws Exception {
        policyIs("maximumAcceptedOffers", 2);
        long[] offers = new long[6];
        offers[0] = released(application);
        for (int i = 1; i < offers.length; i++) {
            offers[i] = released(selectedElsewhere());
        }
        List<Integer> replies = race(offers.length, i -> () -> accept(student, offers[i]).status());
        assertThat(replies.stream().filter(status -> status == 200)).hasSize(2);
        assertThat(replies.stream().filter(status -> status == 409)).hasSize(4);
        assertThat(number("SELECT count(*) FROM offers WHERE status = 'ACCEPTED'")).isEqualTo(2);
    }

    @Test
    void anAcceptanceWaitsForAPolicyChangeInProgressAndFollowsIt() {
        accept(student, released(application));
        long second = released(selectedElsewhere());
        Reply late = whileHolding(
            () -> change(0, PlacedStudentRule.NO_JOBS, 1), () -> accept(student, second));
        assertThat(late.status()).isEqualTo(409);
        assertThat(late.text("message")).contains("at most 1");
    }

    @Test
    void anApplicationWaitsForAPolicyChangeInProgressAndFollowsIt() {
        policyIs("placedStudents", "ANY_JOB");
        long job = jobPaying(500000);
        Reply late = whileHolding(
            () -> change(1, PlacedStudentRule.NO_JOBS, null), () -> tryToApply(student, job));
        assertThat(late.status()).isEqualTo(422);
        assertThat(late.text("message")).contains("already placed");
    }

    @Test
    void aPolicyChangeWaitsForDecisionsInProgressAndKeepsThem() {
        policyIs("placedStudents", "ANY_JOB");
        long job = jobPaying(500000);
        var stricter = policy("maximumAcceptedOffers", 1);
        assertThat(whileHolding(
            () -> applicationService.apply(studentUser, job, new ApplicationRequest(null, null)),
            () -> call("PUT", POLICY, tpo, stricter)).status()).isEqualTo(200);
        assertThat(number("SELECT count(*) FROM applications WHERE job_id = ?", job)).isEqualTo(1);

        long offer = released(application);
        var looser = policy("placedStudents", "ANY_JOB");
        assertThat(whileHolding(() -> offerService.accept(studentUser, offer),
            () -> call("PUT", POLICY, tpo, looser)).status()).isEqualTo(200);
        assertThat(savedStatus(offer)).isEqualTo("ACCEPTED");
    }

    @Test
    void applicationsDoNotWaitForEachOther() {
        eligibleStudent("other");
        String third = eligibleStudent("third");
        long job = jobPaying(500000);
        inTransaction(() -> {
            applicationService.apply(userId("other@example.com"), job, new ApplicationRequest(null, null));
            assertThat(get(threads.submit(() -> tryToApply(third, job).status()))).isEqualTo(201);
        });
    }

    @Test
    void ofTwoOfficersOnlyOneSavesFromTheSamePage() throws Exception {
        var request = policy("maximumAcceptedOffers", 3);
        List<Integer> replies = race(6, i -> () -> call("PUT", POLICY, tpo, request).status());
        assertThat(replies).containsOnlyOnce(200);
        assertThat(replies.stream().filter(status -> status == 409)).hasSize(5);
        assertThat(number("SELECT count(*) FROM audit_logs WHERE action = 'POLICY_UPDATED'")).isEqualTo(1);
    }
}
