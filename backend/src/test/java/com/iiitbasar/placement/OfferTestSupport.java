package com.iiitbasar.placement;

import org.junit.jupiter.api.BeforeEach;
import tools.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** A student who is selected for a job of company A, and requests about offers. */
abstract class OfferTestSupport extends ConcurrencyTestSupport {

    long jobId;
    long application;

    @BeforeEach
    void selectAStudent() {
        saveProfile("POST", 9.0, 2027);
        jobId = publishedJob(companyA);
        application = selected(student);
    }

    long apply(String token) {
        Reply reply = call("POST", "/jobs/" + jobId + "/apply", token, null);
        assertThat(reply.status()).as(reply.raw()).isEqualTo(201);
        return reply.body().get("id").asLong();
    }

    Reply decide(String company, long id, String action) {
        return call("PATCH", "/company/applications/" + id + "/" + action, company, Map.of("reason", "Not a match"));
    }

    long selected(String token) {
        long id = apply(token);
        decide(companyA, id, "shortlist");
        assertThat(decide(companyA, id, "select").status()).isEqualTo(200);
        return id;
    }

    static Map<String, Object> terms() {
        return new HashMap<>(Map.of(
            "jobTitle", "Software  Engineer ", "annualCompensation", 900000, "employmentType", "FULL_TIME",
            "workLocation", " Pune ", "joiningDate", TODAY.plusDays(60).toString(),
            "acceptanceDeadline", TODAY.plusDays(5) + "T18:00", "additionalInstructions", " Bring your documents "));
    }

    Reply release(long applicationId, Map<String, Object> terms) {
        return call("POST", "/company/applications/" + applicationId + "/offers", companyA, terms);
    }

    long released(long applicationId) {
        Reply reply = release(applicationId, terms());
        assertThat(reply.status()).as(reply.raw()).isEqualTo(201);
        return reply.body().get("id").asLong();
    }

    Reply accept(String token, long id) {
        return call("PATCH", "/students/me/offers/" + id + "/accept", token, null);
    }

    Reply decline(String token, long id, String reason) {
        return call("PATCH", "/students/me/offers/" + id + "/decline", token, reason == null ? Map.of() : Map.of("reason", reason));
    }

    Reply revoke(String company, long id) {
        return call("PATCH", "/company/offers/" + id + "/revoke", company, Map.of("reason", " Position closed "));
    }

    /** Moves the offer into the past, so that its deadline was yesterday. */
    void letDeadlinePass(long id) {
        assertThat(jdbc.update("""
            UPDATE offers SET released_at = released_at - interval '10 days',
                acceptance_deadline = acceptance_deadline - interval '6 days' WHERE id = ?""", id)).isEqualTo(1);
    }

    String savedStatus(long id) {
        return jdbc.queryForObject("SELECT status FROM offers WHERE id = ?", String.class, id);
    }

    List<String> notifications(String type) {
        return jdbc.queryForList("SELECT message FROM notifications WHERE type = ? ORDER BY id", String.class, type);
    }

    int number(String sql, Object... values) {
        return jdbc.queryForObject(sql, Integer.class, values);
    }

    JsonNode get(String path, String token) {
        Reply reply = call("GET", path, token, null);
        assertThat(reply.status()).as(reply.raw()).isEqualTo(200);
        return reply.body();
    }
}
