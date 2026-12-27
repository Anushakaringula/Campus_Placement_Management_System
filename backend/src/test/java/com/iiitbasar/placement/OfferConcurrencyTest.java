package com.iiitbasar.placement;

import com.iiitbasar.placement.dto.OfferRequest;
import com.iiitbasar.placement.enums.EmploymentType;
import com.iiitbasar.placement.service.OfferService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Answers, revocations, releases and the expiry at the same time. */
class OfferConcurrencyTest extends OfferTestSupport {

    @Autowired
    private OfferService offerService;

    private long companyUser;
    private long studentUser;

    @BeforeEach
    void findUsers() {
        companyUser = userId("a@example.com");
        studentUser = userId("student@example.com");
    }

    @Test
    void anAcceptanceWaitsForARevocationInProgressAndIsThenRefused() {
        long id = released(application);
        Reply late = whileHolding(() -> offerService.revoke(companyUser, id, "Closed"), () -> accept(student, id));
        assertThat(late.status()).isEqualTo(409);
        assertThat(savedStatus(id)).isEqualTo("REVOKED");
    }

    @Test
    void aRevocationWaitsForAnAcceptanceInProgressAndIsThenRefused() {
        long id = released(application);
        Reply late = whileHolding(() -> offerService.accept(studentUser, id), () -> revoke(companyA, id));
        assertThat(late.status()).isEqualTo(409);
        assertThat(savedStatus(id)).isEqualTo("ACCEPTED");
        assertThat(notifications("OFFER_REVOKED")).isEmpty();
    }

    @Test
    void ofAllAnswersAtTheSameMomentExactlyOneCounts() throws Exception {
        for (int round = 0; round < 5; round++) {
            long id = released(application);
            List<Integer> replies = race(8, i -> () -> switch (i % 4) {
                case 0 -> decline(student, id, null).status();
                case 1 -> revoke(companyA, id).status();
                case 2 -> decline(student, id, "Other plans").status();
                default -> revoke(companyA, id).status();
            });
            assertThat(replies).containsOnlyOnce(200);
            assertThat(replies.stream().filter(status -> status == 409)).hasSize(7);
        }
        long id = released(application);
        List<Integer> replies = race(8, i -> () ->
            (i % 2 == 0 ? accept(student, id) : revoke(companyA, id)).status());
        assertThat(replies).containsOnlyOnce(200);
        assertThat(savedStatus(id)).isEqualTo(replies.indexOf(200) % 2 == 0 ? "ACCEPTED" : "REVOKED");
        assertThat(notifications("OFFER_ACCEPTED").size() + number("SELECT count(*) FROM offers WHERE status IN ('REVOKED', 'DECLINED')"))
            .isEqualTo(6);
    }

    @Test
    void releasesAtTheSameMomentMakeOneOffer() throws Exception {
        List<Integer> replies = race(8, i -> () -> release(application, terms()).status());
        assertThat(replies).containsOnlyOnce(201);
        assertThat(replies.stream().filter(status -> status == 409)).hasSize(7);
        assertThat(notifications("OFFER_RELEASED")).hasSize(1);
    }

    @Test
    void aReleaseWaitsForAnotherOneInProgress() {
        long id = selected(eligibleStudent("other"));
        Reply second = whileHolding(
            () -> offerService.release(companyUser, id, new OfferRequest(
                "SDE", BigDecimal.TEN, EmploymentType.INTERNSHIP, "Pune", TODAY.plusDays(60),
                TODAY.plusDays(5).atTime(18, 0), null)),
            () -> release(id, terms()));
        assertThat(second.status()).isEqualTo(409);
    }

    @Test
    void acceptancesOfOneStudentRunOneAfterTheOther() {
        long elsewhere = jdbc.queryForObject("""
            INSERT INTO applications (student_id, job_id, status)
            SELECT student_id, ?, 'SELECTED' FROM applications WHERE id = ? RETURNING id""",
            Long.class, publishedJob(companyA), application);
        long a = released(application);
        long b = released(elsewhere);
        // Two different offers, so only the lock on the student can make the second one wait.
        Reply second = whileHolding(() -> offerService.accept(studentUser, a), () -> accept(student, b));
        assertThat(second.status()).isEqualTo(200);
    }

    @Test
    void theExpiryTaskSkipsAnOfferInUseAndTwoCopiesShareTheWork() throws Exception {
        long id = released(application);
        letDeadlinePass(id);
        inTransaction(() -> {
            offerService.expireOverdue(100);
            // Another copy of the backend at the same moment neither waits nor closes it twice.
            assertThat(get(threads.submit(() -> offerService.expireOverdue(100)))).isZero();
        });
        assertThat(savedStatus(id)).isEqualTo("EXPIRED");

        long next = released(application);
        letDeadlinePass(next);
        List<Integer> closed = race(8, i -> () -> offerService.expireOverdue(100));
        assertThat(closed.stream().mapToInt(Integer::intValue).sum()).isEqualTo(1);
        assertThat(notifications("OFFER_EXPIRED")).hasSize(2);
    }
}
