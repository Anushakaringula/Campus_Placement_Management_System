package com.iiitbasar.placement;

import tools.jackson.databind.JsonNode;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Requests about recruitment rounds. */
abstract class RoundTestSupport extends ConcurrencyTestSupport {

    static final String REASON = "Marks were added up wrongly";

    long jobId;

    Map<String, Object> round(String type, String name, boolean mandatory) {
        return new HashMap<>(Map.of(
            "type", type, "name", name, "mandatory", mandatory, "instructions", " Bring your ID card ",
            "scheduledAt", TODAY.plusDays(3) + "T10:00", "mode", "OFFLINE", "venue", "Lab 1"));
    }

    String rounds() {
        return "/company/jobs/" + jobId + "/rounds";
    }

    long addRound(String type, String name, boolean mandatory) {
        Reply reply = call("POST", rounds(), companyA, round(type, name, mandatory));
        assertThat(reply.status()).as(reply.raw()).isEqualTo(201);
        JsonNode all = reply.body().get("rounds");
        return all.get(all.size() - 1).get("id").asLong();
    }

    Reply open(long round) {
        return call("PATCH", rounds() + "/" + round + "/open", companyA, null);
    }

    Reply publish(long round) {
        return call("PATCH", rounds() + "/" + round + "/publish", companyA, null);
    }

    JsonNode candidates(long round) {
        Reply reply = call("GET", rounds() + "/" + round + "/candidates", companyA, null);
        assertThat(reply.status()).as(reply.raw()).isEqualTo(200);
        return reply.body();
    }

    JsonNode candidate(long round, long application) {
        for (JsonNode candidate : candidates(round)) {
            if (candidate.get("applicationId").asLong() == application) {
                return candidate;
            }
        }
        throw new AssertionError("no candidate " + application);
    }

    static Map<String, Object> item(long application, String status, int version, String feedback) {
        Map<String, Object> item = new HashMap<>(Map.of("applicationId", application, "status", status, "version", version));
        item.put("feedback", feedback);
        return item;
    }

    Reply save(long round, List<Map<String, Object>> items) {
        return call("PATCH", rounds() + "/" + round + "/results", companyA, Map.of("results", items));
    }

    /** Uses the current version of the row, like a page that was just loaded. */
    Reply save(long round, long application, String status) {
        return save(round, List.of(item(application, status, candidate(round, application).get("version").asInt(), null)));
    }

    /** Moves the round to a few minutes ago, as if time had passed. */
    void letStart(long round) {
        assertThat(jdbc.update("UPDATE recruitment_rounds SET scheduled_at = ? WHERE id = ?",
            LocalDateTime.now(ZoneId.of("Asia/Kolkata")).minusMinutes(5).withNano(0), round)).isEqualTo(1);
    }

    /** Opens the round, gives everybody the result and publishes it. */
    void finish(long round, String status, long... applications) {
        assertThat(open(round).status()).isEqualTo(200);
        letStart(round);
        for (long application : applications) {
            Reply saved = save(round, application, status);
            assertThat(saved.status()).as(saved.raw()).isEqualTo(200);
        }
        Reply published = publish(round);
        assertThat(published.status()).as(published.raw()).isEqualTo(200);
    }

    Reply cancel(long round, Object body) {
        return call("PATCH", rounds() + "/" + round + "/cancel", companyA, body);
    }

    Reply correct(long round, long application, String status) {
        return correct(round, application, status, candidate(round, application).get("version").asInt());
    }

    Reply correct(long round, long application, String status, int version) {
        return call("PATCH", rounds() + "/" + round + "/results/" + application + "/correct", companyA,
            Map.of("status", status, "reason", REASON, "version", version));
    }

    Reply selectMany(Object... applications) {
        return call("PATCH", "/company/jobs/" + jobId + "/applications/select", companyA,
            Map.of("applicationIds", List.of(applications)));
    }

    /** The id of the round that repeats the given one. */
    long replacementOf(long round) {
        return number("SELECT id FROM recruitment_rounds WHERE replaces_round_id = ?", round);
    }

    long apply(String token) {
        Reply reply = call("POST", "/jobs/" + jobId + "/apply", token, null);
        assertThat(reply.status()).as(reply.raw()).isEqualTo(201);
        return reply.body().get("id").asLong();
    }

    long shortlisted(String token) {
        long id = apply(token);
        assertThat(decide(id, "shortlist").status()).isEqualTo(200);
        return id;
    }

    Reply decide(long application, String action) {
        return call("PATCH", "/company/applications/" + application + "/" + action, companyA, Map.of("reason", "Not a match"));
    }

    Reply withdraw(String token, long application) {
        return call("PATCH", "/students/me/applications/" + application + "/withdraw", token, null);
    }

    String applicationStatus(long id) {
        return jdbc.queryForObject("SELECT status FROM applications WHERE id = ?", String.class, id);
    }

    /** The states of all rounds, as the student sees them. */
    List<String> timeline(String token, long application) {
        Reply reply = call("GET", "/students/me/applications/" + application + "/rounds", token, null);
        assertThat(reply.status()).as(reply.raw()).isEqualTo(200);
        List<String> states = new ArrayList<>();
        reply.body().forEach(round -> states.add(round.get("state").asString()));
        return states;
    }

    List<String> notifications(String type) {
        return jdbc.queryForList("SELECT message FROM notifications WHERE type = ? ORDER BY id", String.class, type);
    }

    int number(String sql, Object... values) {
        return jdbc.queryForObject(sql, Integer.class, values);
    }
}
