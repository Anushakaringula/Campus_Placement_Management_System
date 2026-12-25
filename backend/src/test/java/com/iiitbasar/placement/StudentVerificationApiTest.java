package com.iiitbasar.placement;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** TPO review of student profiles, locked fields, and the effect on applying. */
class StudentVerificationApiTest extends ApiTestSupport {

    private Map<String, Object> profile;
    private String review;

    @BeforeEach
    void createPendingProfile() {
        profile = profile("B200001", 8.5, 2027);
        // Review fields sent by the student must be ignored.
        Map<String, Object> request = new HashMap<>(profile);
        request.putAll(Map.of("verificationStatus", "VERIFIED", "reviewedBy", 1, "reviewedAt", "2026-01-01T00:00:00"));

        Reply created = call("POST", "/students/me", student, request);
        assertThat(created.status()).isEqualTo(201);
        assertThat(created.text("verificationStatus")).isEqualTo("PENDING");
        review = "/tpo/students/" + created.body().get("id").asLong();
    }

    @Test
    void onlyAVerifiedStudentCanApply() {
        String apply = "/jobs/" + publishedJob(companyA) + "/apply";

        Reply pending = call("POST", apply, student, null);
        assertThat(pending.status()).isEqualTo(422);
        assertThat(pending.text("message")).contains("waiting for verification");

        Reply verified = call("PATCH", review + "/verify", tpo, profile);
        assertThat(verified.text("verificationStatus")).isEqualTo("VERIFIED");
        assertThat(verified.text("reviewedBy")).isEqualTo("Test User");
        assertThat(verified.body().get("reviewedAt").isNull()).isFalse();

        assertThat(call("POST", apply, student, null).status()).isEqualTo(201);
    }

    @Test
    void returnedProfileIsCorrectedAndReviewedAgain() {
        String apply = "/jobs/" + publishedJob(companyA) + "/apply";
        assertThat(reject("  CGPA does not match  ").text("rejectionReason")).isEqualTo("CGPA does not match");

        JsonNode seen = call("GET", "/students/me", student, null).body();
        assertThat(seen.get("verificationStatus").asString()).isEqualTo("REJECTED");
        assertThat(seen.get("rejectionReason").asString()).isEqualTo("CGPA does not match");
        assertThat(call("POST", apply, student, null).text("message")).contains("returned your profile");
        assertThat(call("PATCH", review + "/verify", tpo, profile).status()).as("not resubmitted yet").isEqualTo(409);
        assertThat(reject("Again").status()).isEqualTo(409);

        profile.put("cgpa", 8.1);
        JsonNode resubmitted = call("PUT", "/students/me", student, profile).body();
        assertThat(resubmitted.get("verificationStatus").asString()).isEqualTo("PENDING");
        assertThat(resubmitted.get("rejectionReason").isNull()).isTrue();
        assertThat(resubmitted.get("reviewedBy").isNull()).isTrue();
        assertThat(call("PATCH", review + "/verify", tpo, profile).status()).isEqualTo(200);
    }

    @Test
    void verifiedAcademicDetailsAreLockedButPhoneIsNot() {
        call("PATCH", review + "/verify", tpo, profile);

        Map<String, Object> changes = Map.of(
            "rollNumber", "B999999", "branch", "ECE", "graduationYear", 2028, "cgpa", 9.9);
        changes.forEach((field, value) -> {
            Map<String, Object> request = new HashMap<>(profile);
            request.put(field, value);
            Reply reply = call("PUT", "/students/me", student, request);
            assertThat(reply.status()).as(field).isEqualTo(409);
            assertThat(reply.text("message")).contains("locked");
        });

        // Same details written differently are not a change.
        profile.putAll(Map.of("rollNumber", " b200001 ", "cgpa", "8.50", "phoneNumber", "9876543210"));
        Reply phone = call("PUT", "/students/me", student, profile);
        assertThat(phone.status()).isEqualTo(200);
        assertThat(phone.text("phoneNumber")).isEqualTo("9876543210");
        assertThat(phone.text("verificationStatus")).isEqualTo("VERIFIED");
    }

    @Test
    void verifyingFailsWhenTheStudentChangedTheProfileMeanwhile() {
        Map<String, Object> seenByTpo = new HashMap<>(profile);
        profile.put("cgpa", 9.9);
        call("PUT", "/students/me", student, profile);

        Reply reply = call("PATCH", review + "/verify", tpo, seenByTpo);
        assertThat(reply.status()).isEqualTo(409);
        assertThat(reply.text("message")).contains("changed this profile");
        assertThat(call("GET", review, tpo, null).text("verificationStatus")).isEqualTo("PENDING");
    }

    @Test
    void returningAVerifiedProfileUnlocksItAndKeepsExistingApplications() {
        call("PATCH", review + "/verify", tpo, profile);
        long first = publishedJob(companyA);
        long second = publishedJob(companyB);
        assertThat(call("POST", "/jobs/" + first + "/apply", student, null).status()).isEqualTo(201);

        assertThat(reject("Please recheck").status()).isEqualTo(200);
        assertThat(call("POST", "/jobs/" + second + "/apply", student, null).status()).isEqualTo(422);
        assertThat(call("GET", "/students/me/applications", student, null).body().get(0).get("status").asString())
            .isEqualTo("APPLIED");
        profile.put("cgpa", 8.2);
        assertThat(call("PUT", "/students/me", student, profile).status()).isEqualTo(200);
    }

    @Test
    void reviewNeedsAReasonAndTheTpoRole() {
        assertThat(reject("  ").status()).isEqualTo(400);
        assertThat(reject("x".repeat(501)).status()).isEqualTo(400);
        assertThat(call("PATCH", review + "/verify", tpo, Map.of()).status()).isEqualTo(400);
        assertThat(call("GET", "/tpo/students/999999", tpo, null).status()).isEqualTo(404);

        String[][] rules = {{"GET", ""}, {"PATCH", "/verify"}, {"PATCH", "/reject"}};
        for (String[] rule : rules) {
            Object body = rule[0].equals("PATCH") ? profile : null;
            assertThat(call(rule[0], review + rule[1], null, body).status()).isEqualTo(401);
            assertThat(call(rule[0], review + rule[1], student, body).status()).isEqualTo(403);
            assertThat(call(rule[0], review + rule[1], companyA, body).status()).isEqualTo(403);
        }
        assertThat(call("PUT", review, tpo, profile).status()).as("TPO cannot edit").isEqualTo(403);
        assertThat(call("GET", "/tpo/dashboard", tpo, null).body().get("verification").get("pending").asLong())
            .isEqualTo(1);
    }

    private Reply reject(String reason) {
        return call("PATCH", review + "/reject", tpo, Map.of("reason", reason));
    }
}
