package com.iiitbasar.placement;

import com.iiitbasar.placement.service.OfferService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class OfferApiTest extends OfferTestSupport {

    @Autowired
    private OfferService offerService;

    // ---------- Releasing ----------

    @Test
    void companyReleasesAnOfferToASelectedStudent() {
        Reply reply = release(application, terms());

        assertThat(reply.status()).as(reply.raw()).isEqualTo(201);
        assertThat(reply.text("status")).isEqualTo("RELEASED");
        assertThat(reply.text("jobTitle")).isEqualTo("Software Engineer");
        assertThat(reply.text("workLocation")).isEqualTo("Pune");
        assertThat(reply.text("additionalInstructions")).isEqualTo("Bring your documents");
        long id = reply.body().get("id").asLong();

        JsonNode mine = get("/students/me/offers", student);
        assertThat(mine).hasSize(1);
        assertThat(mine.get(0).get("annualCompensation").asInt()).isEqualTo(900000);
        assertThat(mine.get(0).get("companyName").asString()).isEqualTo("Company A");
        assertThat(get("/students/me/offers/" + id, student).get("acceptanceDeadline").asString()).startsWith(TODAY.plusDays(5) + "T18:00");
        assertThat(get("/students/me/dashboard", student).get("pendingOffers").asInt()).isEqualTo(1);
        assertThat(notifications("OFFER_RELEASED")).singleElement().asString()
            .contains("Company A", "Software Engineer", "6:00 ").doesNotContain("900000");
        assertThat(number("SELECT count(*) FROM notification_emails e JOIN notifications n ON n.id = e.notification_id WHERE n.type = 'OFFER_RELEASED'"))
            .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT new_state::text FROM audit_logs WHERE action = 'OFFER_RELEASED'", String.class))
            .contains("900000", "FULL_TIME", "RELEASED");
        assertThat(applicant().get("offerStatus").asString()).isEqualTo("RELEASED");
    }

    @Test
    void onlySelectedApplicantsGetOffers() {
        String other = eligibleStudent("other");
        long id = apply(other);
        assertThat(release(id, terms()).status()).isEqualTo(409);
        decide(companyA, id, "shortlist");
        assertThat(release(id, terms()).raw()).contains("Only a selected applicant");
        decide(companyA, id, "reject");
        assertThat(release(id, terms()).status()).isEqualTo(409);
        assertThat(release(999_999, terms()).status()).isEqualTo(404);
        assertThat(number("SELECT count(*) FROM offers")).isZero();
    }

    @Test
    void invalidTermsAreRefused() {
        Reply empty = release(application, Map.of());
        assertThat(empty.status()).isEqualTo(400);
        assertThat(empty.body().get("errors").propertyNames()).containsExactlyInAnyOrder(
            "jobTitle", "annualCompensation", "employmentType", "workLocation", "joiningDate", "acceptanceDeadline");

        Map<String, Map<String, Object>> cases = Map.of(
            "annualCompensation", Map.of("annualCompensation", 0),
            "acceptanceDeadline", Map.of("acceptanceDeadline", TODAY.minusDays(1) + "T10:00"),
            "joiningDate", Map.of("joiningDate", TODAY.plusDays(4).toString()),
            "additionalInstructions", Map.of("additionalInstructions", "x".repeat(2001)));
        cases.forEach((field, change) -> {
            Map<String, Object> request = terms();
            request.putAll(change);
            Reply reply = release(application, request);
            assertThat(reply.status()).as(field).isEqualTo(400);
            assertThat(reply.body().get("errors").has(field)).as(reply.raw()).isTrue();
        });
        Map<String, Object> gig = terms();
        gig.put("employmentType", "GIG");
        assertThat(release(application, gig).status()).isEqualTo(400);
        assertThat(number("SELECT count(*) FROM offers")).isZero();
    }

    @Test
    void anApplicationHasOneActiveOfferAndKeepsItsHistory() {
        long first = released(application);
        assertThat(release(application, terms()).raw()).contains("waiting for an answer");
        revoke(companyA, first);
        long second = released(application);
        decline(student, second, null);
        long third = released(application);
        assertThat(accept(student, third).status()).isEqualTo(200);
        assertThat(release(application, terms()).raw()).contains("already accepted");

        JsonNode history = get("/company/applications/" + application + "/offers", companyA);
        assertThat(List.of(history.get(0), history.get(1), history.get(2)).stream().map(o -> o.get("status").asString()))
            .containsExactly("ACCEPTED", "DECLINED", "REVOKED");
        assertThat(get("/students/me/offers", student)).hasSize(3);
        assertThat(applicant().get("offerStatus").asString()).isEqualTo("ACCEPTED");
    }

    @Test
    void aJobThatIsEditedLaterDoesNotChangeTheOffer() {
        long id = released(application);
        jdbc.update("UPDATE jobs SET title = 'Something else', salary = 1 WHERE id = ?", jobId);
        assertThat(get("/students/me/offers/" + id, student).get("jobTitle").asString()).isEqualTo("Software Engineer");
    }

    // ---------- Answers ----------

    @Test
    void anAcceptedOfferIsFinal() {
        long id = released(application);
        Reply accepted = accept(student, id);
        assertThat(accepted.status()).as(accepted.raw()).isEqualTo(200);
        assertThat(accepted.text("status")).isEqualTo("ACCEPTED");
        assertThat(accepted.body().get("closedAt").isNull()).isFalse();

        assertThat(accept(student, id).raw()).contains("already accepted");
        assertThat(decline(student, id, null).status()).isEqualTo(409);
        assertThat(revoke(companyA, id).status()).isEqualTo(409);
        for (String method : List.of("PUT", "PATCH", "DELETE", "POST")) {
            assertThat(call(method, "/company/offers/" + id, companyA, terms()).status()).as(method).isEqualTo(403);
        }
        JsonNode offer = get("/company/offers/" + id, companyA);
        assertThat(offer.get("status").asString()).isEqualTo("ACCEPTED");
        assertThat(offer.get("annualCompensation").asInt()).isEqualTo(900000);
        assertThat(notifications("OFFER_ACCEPTED")).singleElement().asString().contains("B200001");
        assertThat(number("SELECT count(*) FROM audit_logs WHERE action = 'OFFER_ACCEPTED' AND actor_role = 'STUDENT'")).isEqualTo(1);
    }

    @Test
    void decliningWorksWithAndWithoutAReason() {
        long first = released(application);
        assertThat(decline(student, first, "x".repeat(501)).status()).isEqualTo(400);
        assertThat(decline(student, first, " Higher studies ").text("reason")).isEqualTo("Higher studies");
        assertThat(notifications("OFFER_DECLINED").getFirst()).contains("Reason: Higher studies");
        assertThat(accept(student, first).raw()).contains("already declined");
        long second = released(application);
        assertThat(decline(student, second, "  ").body().get("reason").isNull()).isTrue();
        assertThat(notifications("OFFER_DECLINED").getLast()).doesNotContain("Reason");
    }

    @Test
    void revokingNeedsAReasonAndTellsTheStudent() {
        long id = released(application);
        String path = "/company/offers/" + id + "/revoke";
        assertThat(call("PATCH", path, companyA, Map.of()).body().get("errors").has("reason")).isTrue();
        assertThat(call("PATCH", path, companyA, Map.of("reason", " ")).status()).isEqualTo(400);
        assertThat(revoke(companyA, id).text("reason")).isEqualTo("Position closed");
        assertThat(accept(student, id).raw()).contains("has revoked");
        assertThat(notifications("OFFER_REVOKED")).singleElement().asString().contains("Reason: Position closed");
        assertThat(jdbc.queryForObject("SELECT new_state::text FROM audit_logs WHERE action = 'OFFER_REVOKED'", String.class))
            .contains("Position closed", "REVOKED");
    }

    @Test
    void anAnswerChangesNeitherTheApplicationNorTheEligibilityRule() {
        decline(student, released(application), null);
        assertThat(jdbc.queryForObject("SELECT status FROM applications WHERE id = ?", String.class, application)).isEqualTo("SELECTED");
        jobId = publishedJob(companyB);
        assertThat(call("POST", "/jobs/" + jobId + "/apply", student, null).status()).as("still counts as placed").isNotEqualTo(201);
    }

    // ---------- Expiry ----------

    @Test
    void anOfferIsExpiredFromTheDeadlineOnEvenBeforeTheTaskRuns() {
        long id = released(application);
        letDeadlinePass(id);
        assertThat(savedStatus(id)).isEqualTo("RELEASED");

        assertThat(accept(student, id).raw()).contains("deadline has passed");
        assertThat(decline(student, id, null).status()).isEqualTo(409);
        assertThat(revoke(companyA, id).status()).isEqualTo(409);
        assertThat(get("/students/me/offers/" + id, student).get("status").asString()).isEqualTo("EXPIRED");
        assertThat(get("/students/me/dashboard", student).get("pendingOffers").asInt()).isZero();
        assertThat(applicant().get("offerStatus").asString()).isEqualTo("EXPIRED");
        assertThat(search("status=EXPIRED")).containsExactly(id);
        assertThat(search("status=RELEASED")).isEmpty();
        assertThat(get("/tpo/offers/summary", tpo).get("offers").get("expired").asInt()).isEqualTo(1);
    }

    @Test
    void theTaskClosesOverdueOffersOnceAndTellsBothSides() {
        long overdue = released(application);
        long waiting = released(selected(eligibleStudent("other")));
        letDeadlinePass(overdue);

        assertThat(offerService.expireOverdue(100)).isEqualTo(1);
        assertThat(offerService.expireOverdue(100)).isZero();

        assertThat(savedStatus(overdue)).isEqualTo("EXPIRED");
        assertThat(savedStatus(waiting)).isEqualTo("RELEASED");
        assertThat(number("SELECT count(*) FROM offers WHERE closed_at = acceptance_deadline")).isEqualTo(1);
        assertThat(notifications("OFFER_EXPIRED")).hasSize(1);
        assertThat(notifications("OFFER_UNANSWERED")).singleElement().asString().contains("B200001");

        JsonNode record = get("/tpo/audit-logs?action=OFFER_EXPIRED", tpo).get("items").get(0);
        assertThat(record.get("actorName").asString()).isEqualTo("System");
        assertThat(record.get("actorRole").isNull()).isTrue();
        assertThat(get("/tpo/audit-logs/" + record.get("id").asLong(), tpo).get("actorId").isNull()).isTrue();
    }

    @Test
    void aNewOfferCanFollowAnExpiredOneBeforeTheTaskRuns() {
        long old = released(application);
        letDeadlinePass(old);
        long next = released(application);
        assertThat(savedStatus(old)).isEqualTo("EXPIRED");
        assertThat(savedStatus(next)).isEqualTo("RELEASED");
        assertThat(notifications("OFFER_EXPIRED")).hasSize(1);
        assertThat(offerService.expireOverdue(100)).isZero();
    }

    // ---------- TPO ----------

    @Test
    void theTpoFiltersOffers() {
        long first = released(application);
        String other = eligibleStudent("other");
        jdbc.update("UPDATE users SET name = 'Per_cent' WHERE email = 'other@example.com'");
        long second = released(selected(other));
        accept(other, second);

        assertThat(search("")).containsExactly(second, first);
        assertThat(search("status=ACCEPTED")).containsExactly(second);
        assertThat(search("status=RELEASED")).containsExactly(first);
        assertThat(search("search=b2000")).containsExactly(first);
        assertThat(search("search=per_")).containsExactly(second);
        assertThat(search("search=_")).as("_ is no wildcard").containsExactly(second);
        assertThat(search("branch=CSE")).hasSize(2);
        assertThat(search("branch=ECE")).isEmpty();
        assertThat(search("companyId=" + companyId("Company A") + "&branch=CSE&status=ACCEPTED&search=other")).containsExactly(second);
        assertThat(search("companyId=" + companyId("Company B"))).isEmpty();
        JsonNode page = get("/tpo/offers?size=1&page=1", tpo);
        assertThat(page.get("totalItems").asInt()).isEqualTo(2);
        assertThat(page.get("items").get(0).get("id").asLong()).isEqualTo(first);
        assertThat(call("GET", "/tpo/offers?status=MAYBE", tpo, null).status()).isEqualTo(400);
        assertThat(call("GET", "/tpo/offers?size=1000", tpo, null).status()).isEqualTo(400);
        assertThat(get("/tpo/offers/" + first, tpo).get("rollNumber").asString()).isEqualTo("B200001");
        assertThat(call("GET", "/tpo/offers/999999", tpo, null).status()).isEqualTo(404);
    }

    /** One student accepts two offers, another is only selected. */
    @Test
    void offersAndStudentsAreCountedSeparately() {
        long secondJob = publishedJob(companyB);
        String other = eligibleStudent("other");
        selected(other);
        // Applied before the first selection in real life. The rule of eligibility is not the topic here.
        long elsewhere = jdbc.queryForObject("""
            INSERT INTO applications (student_id, job_id, status)
            SELECT student_id, ?, 'SELECTED' FROM applications WHERE id = ? RETURNING id""", Long.class, secondJob, application);
        long a = released(application);
        long b = call("POST", "/company/applications/" + elsewhere + "/offers", companyB, terms()).body().get("id").asLong();
        assertThat(accept(student, a).status()).isEqualTo(200);
        assertThat(accept(student, b).status()).isEqualTo(200);

        JsonNode summary = get("/tpo/offers/summary", tpo);
        assertThat(summary.get("offers").get("total").asInt()).isEqualTo(2);
        assertThat(summary.get("offers").get("accepted").asInt()).isEqualTo(2);
        assertThat(summary.get("offers").get("studentsWithAcceptedOffer").asInt()).isEqualTo(1);
        assertThat(summary.get("selectedStudents").asInt()).isEqualTo(2);
        assertThat(get("/tpo/dashboard", tpo).get("offers").get("studentsWithAcceptedOffer").asInt()).isEqualTo(1);
    }

    // ---------- Access ----------

    @Test
    void everybodyReachesOnlyTheirOwnOffers() {
        long id = released(application);
        String stranger = eligibleStudent("stranger");

        assertThat(get("/students/me/offers", stranger)).isEmpty();
        assertThat(call("GET", "/students/me/offers/" + id, stranger, null).status()).isEqualTo(404);
        assertThat(accept(stranger, id).status()).isEqualTo(404);
        assertThat(decline(stranger, id, null).status()).isEqualTo(404);
        register("noprofile@example.com");
        assertThat(accept(login("noprofile@example.com"), id).status()).isEqualTo(404);

        assertThat(get("/company/offers", companyB)).isEmpty();
        assertThat(call("GET", "/company/offers/" + id, companyB, null).status()).isEqualTo(404);
        assertThat(revoke(companyB, id).status()).isEqualTo(404);
        assertThat(call("GET", "/company/applications/" + application + "/offers", companyB, null).status()).isEqualTo(404);
        assertThat(call("POST", "/company/applications/" + application + "/offers", companyB, terms()).status()).isEqualTo(404);
        assertThat(savedStatus(id)).isEqualTo("RELEASED");
    }

    @Test
    void everyEndpointChecksTheRole() {
        long id = released(application);
        Map<String, String> owner = new HashMap<>();
        owner.put("GET /students/me/offers", student);
        owner.put("GET /students/me/offers/" + id, student);
        owner.put("PATCH /students/me/offers/" + id + "/accept", student);
        owner.put("PATCH /students/me/offers/" + id + "/decline", student);
        owner.put("GET /company/offers", companyA);
        owner.put("GET /company/offers/" + id, companyA);
        owner.put("PATCH /company/offers/" + id + "/revoke", companyA);
        owner.put("GET /company/applications/" + application + "/offers", companyA);
        owner.put("POST /company/applications/" + application + "/offers", companyA);
        owner.put("GET /tpo/offers", tpo);
        owner.put("GET /tpo/offers/summary", tpo);
        owner.put("GET /tpo/offers/" + id, tpo);
        owner.forEach((request, allowed) -> {
            String[] parts = request.split(" ");
            for (String token : List.of(student, companyA, tpo)) {
                if (!token.equals(allowed)) {
                    assertThat(call(parts[0], parts[1], token, Map.of()).status()).as(request).isEqualTo(403);
                }
            }
            assertThat(call(parts[0], parts[1], null, Map.of()).status()).as("nobody " + request).isEqualTo(401);
        });
        assertThat(call("PATCH", "/tpo/offers/" + id, tpo, Map.of()).status()).isEqualTo(403);
        assertThat(savedStatus(id)).isEqualTo("RELEASED");
    }

    private JsonNode applicant() {
        return get("/company/applications/" + application, companyA);
    }

    private List<Long> search(String query) {
        JsonNode items = get("/tpo/offers?" + query, tpo).get("items");
        return items.valueStream().map(offer -> offer.get("id").asLong()).toList();
    }
}
