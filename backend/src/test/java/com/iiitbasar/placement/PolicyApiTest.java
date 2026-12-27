package com.iiitbasar.placement;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PolicyApiTest extends PolicyTestSupport {

    // ---------- Settings ----------

    @Test
    void theDefaultPolicyKeepsTheOldRules() {
        JsonNode policy = get(POLICY, tpo);
        assertThat(policy.get("placementStartsAt").asString()).isEqualTo("SELECTION");
        assertThat(policy.get("placedStudents").asString()).isEqualTo("NO_JOBS");
        assertThat(policy.get("maximumAcceptedOffers").isNull()).isTrue();
        assertThat(policy.get("verificationRequired").asBoolean()).isTrue();
        assertThat(policy.get("graduationYears").size()).isZero();
        assertThat(policy.get("updatedAt").isNull()).isTrue();

        Reply refused = tryToApply(student, jobPaying(5000000));
        assertThat(refused.status()).isEqualTo(422);
        assertThat(refused.text("message"))
            .contains("You are already placed through campus placement, so you cannot apply for more jobs");
    }

    @Test
    void aChangeIsSavedAndNamesItsEditor() {
        Reply saved = savePolicy("placementStartsAt", "OFFER_ACCEPTANCE", "placedStudents", "DREAM_JOBS",
            "maximumAcceptedOffers", 2, "dreamMinimumSalary", 1500000, "dreamMinimumIncrease", 12.5,
            "graduationYears", List.of(2028, 2027, 2027));
        assertThat(saved.status()).as(saved.raw()).isEqualTo(200);

        JsonNode policy = get(POLICY, tpo);
        assertThat(policy.get("version").asLong()).isEqualTo(1).isEqualTo(saved.body().get("version").asLong());
        assertThat(policy.get("dreamMinimumIncrease").asDouble()).isEqualTo(12.5);
        assertThat(policy.get("updatedBy").asString()).isEqualTo("Test User");
        assertThat(policy.get("updatedAt").asString()).startsWith(TODAY.toString());
        assertThat(policy.get("graduationYears").toString()).isEqualTo("[2027,2028]");

        // Only the batches change. This alone must raise the version too.
        assertThat(savePolicy("graduationYears", List.of(2027)).body().get("version").asLong()).isEqualTo(2);
    }

    @Test
    void settingsThatContradictEachOtherAreRefused() {
        record Case(String field, Object... changes) {
        }
        for (Case c : List.of(
                new Case("dreamMinimumSalary", "placedStudents", "DREAM_JOBS"),
                new Case("dreamMinimumSalary", "dreamMinimumSalary", 100),
                new Case("dreamMinimumIncrease", "placedStudents", "ANY_JOB", "dreamMinimumIncrease", 10),
                new Case("dreamMinimumIncrease", "placedStudents", "DREAM_JOBS", "dreamMinimumIncrease", 10),
                new Case("maximumAcceptedOffers", "placementStartsAt", "OFFER_ACCEPTANCE", "placedStudents", "ANY_JOB",
                    "maximumAcceptedOffers", 1),
                new Case("maximumAcceptedOffers", "maximumAcceptedOffers", 0),
                new Case("dreamMinimumSalary", "placedStudents", "DREAM_JOBS", "dreamMinimumSalary", 0),
                new Case("dreamMinimumIncrease", "placedStudents", "DREAM_JOBS", "dreamMinimumIncrease", 1000.5),
                new Case("placementStartsAt", "placementStartsAt", null),
                new Case("verificationRequired", "verificationRequired", null),
                new Case("graduationYears", "graduationYears", List.of(1999)))) {
            Reply reply = savePolicy(c.changes());
            assertThat(reply.status()).as("%s: %s", c.field(), reply.raw()).isEqualTo(400);
            assertThat(reply.body().get("errors").has(c.field())).as(reply.raw()).isTrue();
        }
        assertThat(savePolicy("placementStartsAt", "SOMETIMES").status()).isEqualTo(400);
        assertThat(get(POLICY, tpo).get("version").asLong()).isZero();
        assertThat(number("SELECT count(*) FROM audit_logs WHERE resource_type = 'PLACEMENT_POLICY'")).isZero();
    }

    @Test
    void anOldPageCannotOverwriteANewerPolicy() {
        var old = policy("placedStudents", "ANY_JOB");
        policyIs("maximumAcceptedOffers", 3);
        Reply late = call("PUT", POLICY, tpo, old);
        assertThat(late.status()).isEqualTo(409);
        assertThat(get(POLICY, tpo).get("placedStudents").asString()).isEqualTo("NO_JOBS");
    }

    @Test
    void onlyTheTpoReachesThePolicy() {
        for (String token : new String[] {student, companyA}) {
            assertThat(call("GET", POLICY, token, null).status()).isEqualTo(403);
            assertThat(call("PUT", POLICY, token, policy("placedStudents", "ANY_JOB")).status()).isEqualTo(403);
        }
        assertThat(call("PUT", POLICY, null, policy()).status()).isEqualTo(401);
        for (String method : new String[] {"POST", "DELETE"}) {
            assertThat(call(method, POLICY, tpo, method.equals("POST") ? policy() : null).status()).isEqualTo(403);
        }
        assertThat(call("GET", "/students/me/placement-policy", tpo, null).status()).isEqualTo(403);
        assertThat(call("GET", "/students/me/placement-policy", companyA, null).status()).isEqualTo(403);
        assertThat(call("PUT", "/students/me/placement-policy", student, policy()).status()).isEqualTo(403);
        assertThat(get(POLICY, tpo).get("version").asLong()).isZero();
    }

    // ---------- Applying ----------

    @Test
    void fromAcceptanceOnlyAnAcceptedOfferCounts() {
        policyIs("placementStartsAt", "OFFER_ACCEPTANCE");
        long offer = released(application);

        assertThat(tryToApply(student, jobPaying(100000)).status()).as("selected, offer waiting").isEqualTo(201);
        decline(student, offer, null);
        assertThat(tryToApply(student, jobPaying(100000)).status()).as("declined").isEqualTo(201);
        long revoked = released(application);
        revoke(companyA, revoked);
        long expired = released(application);
        letDeadlinePass(expired);
        assertThat(tryToApply(student, jobPaying(100000)).status()).as("revoked and expired").isEqualTo(201);

        long next = jobPaying(100000);
        JsonNode standing = get("/students/me/placement-policy", student);
        assertThat(standing.get("placed").asBoolean()).isFalse();
        assertThat(standing.get("standing").toString()).isEqualTo("""
            {"selections":1,"pending":0,"accepted":0,"declined":1,"expired":1,"revoked":1,"bestAccepted":null}""");

        assertThat(accept(student, released(application)).status()).isEqualTo(200);
        Reply refused = tryToApply(student, next);
        assertThat(refused.status()).isEqualTo(422);
        assertThat(refused.text("message")).contains("You accepted an offer. You are already placed");
        JsonNode eligibility = get("/jobs/" + next, student).get("eligibility");
        assertThat(eligibility.get("policyRestricted").asBoolean()).isTrue();
        assertThat(eligibility.get("criteria").get(0).get("actual").asString())
            .isEqualTo("Selected by 1 company. Offers: 1 accepted, 1 declined, 1 expired, 1 revoked");
    }

    @Test
    void aPlacedStudentReachesOnlyDreamJobs() {
        policyIs("placementStartsAt", "OFFER_ACCEPTANCE", "placedStudents", "DREAM_JOBS", "dreamMinimumIncrease", 50);
        accept(student, released(application)); // 9,00,000
        Reply refused = tryToApply(student, jobPaying(1349999));
        assertThat(refused.status()).isEqualTo(422);
        assertThat(refused.text("message")).contains("₹13,50,000", "₹13,49,999");
        assertThat(tryToApply(student, jobPaying(1350000)).status()).isEqualTo(201);
    }

    @Test
    void verificationAndBatchesFollowThePolicy() {
        String other = eligibleStudent("other");
        jdbc.update("UPDATE students SET verification_status = 'PENDING', reviewed_at = NULL, reviewed_by = NULL WHERE roll_number = 'OTHER'");
        assertThat(tryToApply(other, jobPaying(1)).status()).isEqualTo(422);
        policyIs("verificationRequired", false);
        assertThat(tryToApply(other, jobPaying(1)).status()).isEqualTo(201);

        policyIs("verificationRequired", false, "graduationYears", List.of(2028));
        assertThat(tryToApply(other, jobPaying(1)).text("message")).contains("only 2028 graduates");
    }

    @Test
    void aNewPolicyLeavesOngoingRecruitmentAlone() {
        policyIs("placedStudents", "ANY_JOB");
        long running = tryToApply(student, jobPaying(1200000)).body().get("id").asLong();
        long accepted = released(application);
        accept(student, accepted);

        policyIs("graduationYears", List.of(2030), "maximumAcceptedOffers", 1);
        assertThat(savedStatus(accepted)).isEqualTo("ACCEPTED");
        // The application from before still goes all the way to an offer.
        assertThat(decide(companyB, running, "shortlist").status()).isEqualTo(200);
        assertThat(decide(companyB, running, "select").status()).isEqualTo(200);
        assertThat(call("POST", "/company/applications/" + running + "/offers", companyB, terms()).status()).isEqualTo(201);
    }

    // ---------- Accepting ----------

    @Test
    void theMaximumStopsOneMoreAcceptanceButNotADecline() {
        long first = released(application);
        long second = released(selectedElsewhere());
        policyIs("maximumAcceptedOffers", 1);
        assertThat(accept(student, first).status()).isEqualTo(200);

        Reply refused = accept(student, second);
        assertThat(refused.status()).isEqualTo(409);
        String problem = "You have already accepted 1 offer. The placement policy allows at most 1, so you cannot accept another one";
        assertThat(refused.text("message")).isEqualTo(problem);
        assertThat(savedStatus(second)).isEqualTo("RELEASED");
        assertThat(get("/students/me/placement-policy", student).get("acceptanceProblem").asString()).isEqualTo(problem);
        assertThat(accept(student, first).text("message")).as("its own state explains more").contains("already accepted");

        policyIs("maximumAcceptedOffers", 2);
        assertThat(get("/students/me/placement-policy", student).get("acceptanceProblem").isNull()).isTrue();
        assertThat(accept(student, second).status()).isEqualTo(200);

        // A lower maximum later does not take anything away.
        policyIs("maximumAcceptedOffers", 1);
        assertThat(number("SELECT count(*) FROM offers WHERE status = 'ACCEPTED'")).isEqualTo(2);
        assertThat(decline(student, released(selectedElsewhere()), null).status()).isEqualTo(200);
    }

    // ---------- History and notifications ----------

    @Test
    void theHistoryHasOnlyWhatChanged() {
        policyIs("placedStudents", "DREAM_JOBS", "dreamMinimumSalary", 2000000);
        policyIs("placedStudents", "DREAM_JOBS", "dreamMinimumSalary", 2000000.0);
        JsonNode records = get("/tpo/audit-logs?resourceType=PLACEMENT_POLICY", tpo).get("items");
        assertThat(records.size()).as("saving the same again is no change").isEqualTo(1);
        assertThat(get(POLICY, tpo).get("version").asLong()).isEqualTo(1);
        JsonNode record = get("/tpo/audit-logs/" + records.get(0).get("id").asLong(), tpo);
        assertThat(record.get("previousState").toString()).contains("NO_JOBS").doesNotContain("verificationRequired");
        assertThat(record.get("newState").toString()).contains("DREAM_JOBS", "2000000");
    }

    @Test
    void onlyAffectedStudentsAreTold() {
        eligibleStudent("verified");
        eligibleStudent("waiting");
        jdbc.update("UPDATE students SET verification_status = 'PENDING', reviewed_at = NULL, reviewed_by = NULL WHERE roll_number = 'WAITING'");
        jdbc.update("UPDATE students SET graduation_year = 2028 WHERE roll_number = 'VERIFIED'");

        policyIs("placedStudents", "ANY_JOB");
        assertThat(told()).as("selected students").containsExactly("student@example.com");
        policyIs("placedStudents", "ANY_JOB", "verificationRequired", false);
        assertThat(told()).as("profiles waiting for review").containsExactly("waiting@example.com");
        policyIs("placedStudents", "ANY_JOB", "verificationRequired", false, "graduationYears", List.of(2027));
        assertThat(told()).as("batches that lost their place").containsExactly("verified@example.com");
        policyIs("placedStudents", "ANY_JOB", "verificationRequired", false, "graduationYears", List.of(2027));
        assertThat(told()).as("no change").isEmpty();
        assertThat(number("SELECT count(*) FROM notification_emails e JOIN notifications n ON n.id = e.notification_id WHERE n.type = 'POLICY_CHANGED'")).isZero();
    }

    /** Who was told since the last call. */
    private List<String> told() {
        return jdbc.queryForList("""
            WITH gone AS (DELETE FROM notifications WHERE type = 'POLICY_CHANGED' RETURNING user_id)
            SELECT u.email FROM gone JOIN users u ON u.id = gone.user_id ORDER BY 1""", String.class);
    }

    @Test
    void aNewJobIsAnnouncedToThoseWhoCanApplyUnderThePolicy() {
        jdbc.update("DELETE FROM notifications");
        jobPaying(500000);
        assertThat(notifications("JOB_PUBLISHED")).as("the placed student cannot apply").isEmpty();
        policyIs("placedStudents", "DREAM_JOBS", "dreamMinimumSalary", 1000000);
        jobPaying(999999);
        assertThat(notifications("JOB_PUBLISHED")).isEmpty();
        jobPaying(1000000);
        assertThat(notifications("JOB_PUBLISHED")).hasSize(1);
    }
}
