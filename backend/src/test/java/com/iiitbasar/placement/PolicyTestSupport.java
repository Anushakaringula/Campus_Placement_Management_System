package com.iiitbasar.placement;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Changing the policy through the API, on top of a selected student with or without offers. */
abstract class PolicyTestSupport extends OfferTestSupport {

    static final String POLICY = "/tpo/placement-policy";

    /** The present policy as a request. Tests change single values. */
    Map<String, Object> policy(Object... changes) {
        Map<String, Object> request = new HashMap<>(Map.of(
            "version", get(POLICY, tpo).get("version").asLong(), "placementStartsAt", "SELECTION",
            "placedStudents", "NO_JOBS", "verificationRequired", true, "graduationYears", List.of()));
        for (int i = 0; i < changes.length; i += 2) {
            request.put((String) changes[i], changes[i + 1]);
        }
        return request;
    }

    Reply savePolicy(Object... changes) {
        return call("PUT", POLICY, tpo, policy(changes));
    }

    void policyIs(Object... changes) {
        Reply reply = savePolicy(changes);
        assertThat(reply.status()).as(reply.raw()).isEqualTo(200);
    }

    long jobPaying(int salary) {
        Map<String, Object> request = job(TODAY.plusDays(5));
        request.put("salary", BigDecimal.valueOf(salary));
        long id = createJob(companyB, request);
        assertThat(call("PATCH", "/company/jobs/" + id + "/publish", companyB, null).status()).isEqualTo(200);
        return id;
    }

    Reply tryToApply(String token, long job) {
        return call("POST", "/jobs/" + job + "/apply", token, null);
    }

    /** A second selection of the same student, as if both companies had selected at a time when that was possible. */
    long selectedElsewhere() {
        return jdbc.queryForObject("""
            INSERT INTO applications (student_id, job_id, status)
            SELECT student_id, ?, 'SELECTED' FROM applications WHERE id = ? RETURNING id""",
            Long.class, publishedJob(companyA), application);
    }
}
