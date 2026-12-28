package com.iiitbasar.placement;

import com.iiitbasar.placement.dto.OfferRequest;
import com.iiitbasar.placement.enums.EmploymentType;
import com.iiitbasar.placement.service.JobService;
import com.iiitbasar.placement.service.OfferService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** A job never has more waiting and accepted offers than vacancies, also when requests arrive together. */
class VacancyApiTest extends OfferTestSupport {

    @Autowired
    private OfferService offerService;

    @Autowired
    private JobService jobService;

    private Reply change(String token, Object vacancies) {
        return call("PATCH", "/company/jobs/" + jobId + "/vacancies", token, Map.of("vacancies", vacancies));
    }

    private void vacancies(int number) {
        assertThat(change(companyA, number).status()).isEqualTo(200);
    }

    private int activeOffers() {
        return number("SELECT count(*) FROM offers WHERE status IN ('RELEASED', 'ACCEPTED')");
    }

    @Test
    void theLastPlaceIsGivenOnceAndADeclinedOrRevokedOfferFreesIt() {
        long second = selected(eligibleStudent("second"));
        vacancies(1);
        long first = released(application);

        Reply full = release(second, terms());
        assertThat(full.status()).isEqualTo(409);
        assertThat(full.raw()).contains("1 of 1");

        assertThat(decline(student, first, null).status()).isEqualTo(200);
        long offer = released(second);
        assertThat(release(application, terms()).status()).isEqualTo(409);
        assertThat(revoke(companyA, offer).status()).isEqualTo(200);

        long again = released(application);
        assertThat(accept(student, again).status()).isEqualTo(200);
        assertThat(release(second, terms()).status()).as("an accepted offer keeps its place").isEqualTo(409);
    }

    @Test
    void anOverdueOfferFreesItsPlaceBeforeTheBackgroundTaskRuns() {
        long second = selected(eligibleStudent("second"));
        vacancies(1);
        long overdue = released(application);
        letDeadlinePass(overdue);
        assertThat(get("/company/jobs/" + jobId, companyA).get("placesUsed").asInt()).isZero();

        released(second);

        assertThat(savedStatus(overdue)).isEqualTo("EXPIRED");
        assertThat(notifications("OFFER_EXPIRED")).isNotEmpty();
    }

    @Test
    void aJobFromBeforeVacanciesExistedGetsNoOffersUntilTheCompanySetsThem() {
        jdbc.update("UPDATE jobs SET vacancies = NULL WHERE id = ?", jobId);

        Reply refused = release(application, terms());
        assertThat(refused.status()).isEqualTo(409);
        assertThat(refused.raw()).contains("Set the number of vacancies");

        call("PATCH", "/company/jobs/" + jobId + "/close", companyA, null);
        vacancies(1);
        released(application);
    }

    @Test
    void theNumberCannotGoBelowThePlacesInUse() {
        long second = selected(eligibleStudent("second"));
        released(application);
        accept(student, number("SELECT max(id) FROM offers"));
        released(second);

        Reply reply = change(companyA, 1);
        assertThat(reply.status()).isEqualTo(400);
        assertThat(reply.body().get("errors").get("vacancies").asString()).contains("2 places");

        vacancies(2);
        assertThat(get("/company/jobs/" + jobId, companyA).get("placesUsed").asInt()).isEqualTo(2);
        assertThat(jdbc.queryForObject("""
            SELECT previous_state->>'vacancies' || '>' || (new_state->>'vacancies') FROM audit_logs
            WHERE action = 'JOB_VACANCIES_CHANGED'""", String.class)).isEqualTo("50>2");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 10_001})
    void invalidNumbersAreRefused(int number) {
        assertThat(change(companyA, number).body().get("errors").has("vacancies")).isTrue();
        assertThat(call("PATCH", "/company/jobs/" + jobId + "/vacancies", companyA, Map.of()).status()).isEqualTo(400);
    }

    @Test
    void onlyTheOwningCompanyCanChangeIt() {
        assertThat(change(companyB, 3).status()).isEqualTo(404);
        assertThat(change(tpo, 3).status()).isEqualTo(403);
        assertThat(change(student, 3).status()).isEqualTo(403);
        assertThat(change(null, 3).status()).isEqualTo(401);
        assertThat(get("/jobs/" + jobId, student).has("placesUsed")).isFalse();
    }

    // ---------- At the same time ----------

    @Test
    void simultaneousOffersNeverExceedTheVacancies() throws Exception {
        List<Long> applications = new ArrayList<>(List.of(application));
        for (int i = 1; i < 8; i++) {
            applications.add(selected(eligibleStudent("student" + i)));
        }
        vacancies(2);

        for (int round = 0; round < 3; round++) {
            List<Integer> replies = race(8, i -> () -> release(applications.get(i), terms()).status());
            assertThat(replies.stream().filter(status -> status == 201)).hasSize(2);
            assertThat(replies.stream().filter(status -> status == 409)).hasSize(6);
            assertThat(activeOffers()).isEqualTo(2);
            jdbc.queryForList("SELECT id FROM offers WHERE status = 'RELEASED'", Long.class)
                .forEach(id -> assertThat(revoke(companyA, id).status()).isEqualTo(200));
        }
    }

    @Test
    void loweringTheNumberWaitsForAReleaseInProgress() {
        long second = selected(eligibleStudent("second"));
        released(application);
        long company = userId("a@example.com");

        Reply late = whileHolding(() -> offerService.release(company, second, request()), () -> change(companyA, 1));

        assertThat(late.status()).isEqualTo(400);
        assertThat(activeOffers()).isEqualTo(2);
    }

    @Test
    void aReleaseWaitsForALowerNumberInProgress() {
        long second = selected(eligibleStudent("second"));
        released(application);
        long company = userId("a@example.com");

        Reply late = whileHolding(() -> jobService.changeVacancies(company, jobId, 1), () -> release(second, terms()));

        assertThat(late.status()).isEqualTo(409);
        assertThat(activeOffers()).isEqualTo(1);
    }

    /** The student answered in time, but the deadline passes before the answer is committed. */
    @Test
    void aReleaseWaitsForAnAnswerThatWasJustInTime() {
        long second = selected(eligibleStudent("second"));
        vacancies(1);
        long offer = released(application);
        letDeadlinePass(offer);
        // accept() would refuse it now, so its last step is done in SQL. The row stays locked.
        Reply late = whileHolding(
            () -> jdbc.update("""
                UPDATE offers SET status = 'ACCEPTED', closed_at = acceptance_deadline - interval '1 second'
                WHERE id = ?""", offer),
            () -> release(second, terms()));

        assertThat(late.status()).isEqualTo(409);
        assertThat(savedStatus(offer)).isEqualTo("ACCEPTED");
        assertThat(activeOffers()).isEqualTo(1);
    }

    private static OfferRequest request() {
        return new OfferRequest(
            "SDE", BigDecimal.TEN, EmploymentType.INTERNSHIP, "Pune",
            TODAY.plusDays(60), TODAY.plusDays(5).atTime(18, 0), null);
    }
}
