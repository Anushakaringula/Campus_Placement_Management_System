package com.iiitbasar.placement;

import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Academic details, standard branches, skills, the new job rules, and what they do to verification and applying. */
class AdvancedEligibilityApiTest extends ApiTestSupport {

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    // ---------- Branches ----------

    @Test
    void everyLoggedInUserCanListBranches() {
        assertThat(call("GET", "/branches", null, null).status()).isEqualTo(401);
        for (String token : List.of(student, companyA, tpo)) {
            JsonNode branches = call("GET", "/branches", token, null).body();
            assertThat(branches.size()).isEqualTo(9);
            assertThat(branches.get(0).get("code").asString()).isEqualTo("AIML");
        }
    }

    @Test
    void aProfileNeedsAStandardBranch() {
        Map<String, Object> profile = profile("B200001", 8.5, 2027);
        profile.put("branch", "Basket weaving");
        Reply unknown = call("POST", "/students/me", student, profile);
        assertThat(unknown.status()).isEqualTo(400);
        assertThat(unknown.body().get("errors").get("branch").asString()).isEqualTo("Choose a branch from the list");

        profile.put("branch", " cse ");
        Reply created = call("POST", "/students/me", student, profile);
        assertThat(created.text("branch")).isEqualTo("CSE");
        assertThat(created.text("branchName")).isEqualTo("Computer Science and Engineering");
    }

    // ---------- Academic details ----------

    @Test
    void newDetailsAreSavedAndReturned() {
        Reply created = call("POST", "/students/me", student, complete());

        assertThat(created.status()).as(created.raw()).isEqualTo(201);
        assertThat(created.text("degree")).isEqualTo("BTECH");
        assertThat(created.text("preDegreeQualification")).isEqualTo("PUC");
        assertThat(created.body().get("preDegreePercentage").asDouble()).isEqualTo(88.5);
        assertThat(created.body().get("activeBacklogs").asInt()).isZero();
        assertThat(created.body().get("totalBacklogs").asInt()).isEqualTo(2);
    }

    @Test
    void inconsistentDetailsAreRejectedWithAMessageForTheRightField() {
        assertInvalid(Map.of("activeBacklogs", 3, "totalBacklogs", 2), "activeBacklogs");
        assertInvalid(Map.of("activeBacklogs", 1), "totalBacklogs");
        assertInvalid(Map.of("totalBacklogs", 1), "activeBacklogs");
        assertInvalid(Map.of("preDegreeQualification", "DIPLOMA"), "preDegreePercentage");
        assertInvalid(Map.of("preDegreePercentage", 70), "preDegreeQualification");
        assertInvalid(Map.of("tenthPercentage", 100.01), "tenthPercentage");
        assertInvalid(Map.of("tenthPercentage", 80.123), "tenthPercentage");
        assertInvalid(Map.of("activeBacklogs", -1, "totalBacklogs", 0), "activeBacklogs");

        Map<String, Object> request = profile("B200001", 8.5, 2027);
        request.put("degree", "PHD");
        assertThat(call("POST", "/students/me", student, request).status()).isEqualTo(400);
        assertThat(count("students")).isZero();
    }

    private void assertInvalid(Map<String, Object> details, String field) {
        Map<String, Object> request = profile("B200001", 8.5, 2027);
        request.putAll(details);
        Reply reply = call("POST", "/students/me", student, request);
        assertThat(reply.status()).as(details.toString()).isEqualTo(400);
        assertThat(reply.body().get("errors").propertyNames()).as(details.toString()).containsExactly(field);
    }

    // ---------- Verification ----------

    @Test
    void addingAMissingDetailToAVerifiedProfileSendsItBackForReview() {
        saveProfile("POST", 9.0, 2027);
        long jobId = publishedJob(companyA);

        // Saving without a change, or only the phone number, keeps the verification.
        Map<String, Object> request = profile("B200001", 9.0, 2027);
        request.put("phoneNumber", "9000000001");
        assertThat(update(request).text("verificationStatus")).isEqualTo("VERIFIED");

        request.put("tenthPercentage", 91.5);
        Reply added = update(request);
        assertThat(added.text("verificationStatus")).isEqualTo("PENDING");
        assertThat(added.body().get("reviewedAt").isNull()).isTrue();
        Reply blocked = call("POST", "/jobs/" + jobId + "/apply", student, null);
        assertThat(blocked.status()).isEqualTo(422);
        assertThat(blocked.text("message")).contains("waiting for verification");

        // The TPO must have seen the new value.
        String verify = "/tpo/students/" + added.body().get("id").asLong() + "/verify";
        assertThat(call("PATCH", verify, tpo, profile("B200001", 9.0, 2027)).status()).isEqualTo(409);
        assertThat(call("PATCH", verify, tpo, request).text("verificationStatus")).isEqualTo("VERIFIED");
        assertThat(call("POST", "/jobs/" + jobId + "/apply", student, null).status()).isEqualTo(201);
    }

    @Test
    void verifiedDetailsCannotBeChangedOrRemoved() {
        call("POST", "/students/me", student, complete());
        verifyInSql();

        Map<String, Object> changes = new HashMap<>(Map.of("degree", "MTECH", "tenthPercentage", 95,
            "preDegreePercentage", 99, "preDegreeQualification", "DIPLOMA", "activeBacklogs", 1, "totalBacklogs", 0));
        changes.forEach((field, value) -> {
            Map<String, Object> request = complete();
            request.put(field, value);
            assertThat(update(request).status()).as(field).isEqualTo(409);
        });
        Map<String, Object> removed = complete();
        removed.remove("tenthPercentage");
        assertThat(update(removed).status()).as("removing a value is a change").isEqualTo(409);

        // Written differently, but the same.
        Map<String, Object> same = complete();
        same.put("tenthPercentage", "91.50");
        assertThat(update(same).text("verificationStatus")).isEqualTo("VERIFIED");
    }

    @Test
    void anOlderProfileWithAnUnknownBranchTextKeepsWorking() {
        saveProfile("POST", 9.0, 2027);
        // As migration 004 leaves a row that it does not recognise.
        jdbc.update("UPDATE students SET branch = 'Bio Tech', branch_code = NULL");
        long open = publishedJob(companyA);
        Map<String, Object> rules = job(TODAY.plusDays(5));
        rules.put("eligibleBranches", List.of("CSE"));
        long cseOnly = publish(companyB, rules);

        JsonNode mine = call("GET", "/students/me", student, null).body();
        assertThat(mine.get("branch").asString()).isEqualTo("Bio Tech");
        assertThat(mine.get("branchName").isNull()).isTrue();
        assertThat(call("POST", "/jobs/" + open + "/apply", student, null).status()).isEqualTo(201);
        assertThat(call("POST", "/jobs/" + cseOnly + "/apply", student, null).text("message"))
            .contains("choose your branch from the list in your profile");
        assertThat(call("GET", "/tpo/dashboard", tpo, null).body().get("studentsByBranch").get(0).get("branch").asString())
            .isEqualTo("BIO TECH");

        Map<String, Object> request = profile("B200001", 9.0, 2027);
        request.putAll(Map.of("branch", "Bio Tech", "phoneNumber", "9000000001"));
        assertThat(update(request).text("verificationStatus")).isEqualTo("VERIFIED");

        // Choosing a standard branch is new information, so it is reviewed.
        request.put("branch", "CSE");
        Reply chosen = update(request);
        assertThat(chosen.text("branch")).isEqualTo("CSE");
        assertThat(chosen.text("verificationStatus")).isEqualTo("PENDING");
    }

    // ---------- Skills ----------

    @Test
    void skillsAreTidiedAndNeverChangeTheVerification() {
        saveProfile("POST", 9.0, 2027);

        Reply saved = skills(student, List.of(" Spring   Boot ", "Java", "java", "SQL"));
        assertThat(saved.text("verificationStatus")).isEqualTo("VERIFIED");
        assertThat(texts(saved.body().get("skills"))).containsExactly("Java", "Spring Boot", "SQL");

        // A different spelling of the same skill replaces the saved one.
        assertThat(texts(skills(student, List.of("JAVA")).body().get("skills"))).containsExactly("JAVA");

        // Saving the profile does not touch the skills.
        assertThat(texts(update(profile("B200001", 9.0, 2027)).body().get("skills"))).containsExactly("JAVA");
        assertThat(skills(student, List.of()).body().get("skills").size()).isZero();
    }

    @Test
    void skillsAreValidatedAndOnlyForTheOwnProfile() {
        assertThat(skills(student, List.of("Java")).status()).as("no profile yet").isEqualTo(404);
        saveProfile("POST", 9.0, 2027);

        for (List<String> bad : List.of(List.of(" "), List.of("x".repeat(51)), java.util.Collections.nCopies(31, "a"))) {
            Reply reply = skills(student, bad);
            assertThat(reply.status()).isEqualTo(400);
            assertThat(reply.body().get("errors").propertyNames()).containsExactly("skills");
        }
        assertThat(call("PUT", "/students/me/skills", student, Map.of()).status()).isEqualTo(400);
        assertThat(skills(null, List.of("Java")).status()).isEqualTo(401);
        assertThat(skills(companyA, List.of("Java")).status()).isEqualTo(403);
        assertThat(skills(tpo, List.of("Java")).status()).isEqualTo(403);
    }

    // ---------- Job rules ----------

    @Test
    void jobRulesAreSavedEditedAndCleared() {
        Map<String, Object> request = strictJob();
        request.put("graduationYears", List.of(2028, 2027, 2027));
        request.put("eligibleBranches", List.of("ece", "CSE", "cse"));
        request.put("requiredSkills", List.of("Java", " java ", "SQL"));
        long id = createJob(companyA, request);

        JsonNode saved = call("GET", "/company/jobs/" + id, companyA, null).body();
        assertThat(texts(saved.get("graduationYears"))).containsExactly("2027", "2028");
        assertThat(saved.get("eligibleBranches").size()).isEqualTo(2);
        assertThat(saved.get("eligibleBranches").get(0).get("name").asString())
            .isEqualTo("Computer Science and Engineering");
        assertThat(texts(saved.get("requiredSkills"))).containsExactly("Java", "SQL");
        assertThat(saved.get("maximumActiveBacklogs").asInt()).isZero();

        // Every rule is optional.
        Reply cleared = call("PUT", "/company/jobs/" + id, companyA, Map.of("title", "Engineer"));
        assertThat(cleared.status()).isEqualTo(200);
        for (String list : List.of("graduationYears", "eligibleBranches", "requiredSkills")) {
            assertThat(cleared.body().get(list).size()).as(list).isZero();
        }
        assertThat(cleared.body().get("minimumTenthPercentage").isNull()).isTrue();
        assertThat(cleared.body().get("maximumActiveBacklogs").isNull()).isTrue();
    }

    @Test
    void invalidJobRulesAreRejected() {
        Map<String, Object> bad = Map.of("minimumTenthPercentage", 101, "minimumPreDegreePercentage", -1,
            "maximumActiveBacklogs", -1, "maximumTotalBacklogs", 101, "requiredSkills", List.of("Java", " "));
        Map<String, Object> request = job(TODAY.plusDays(5));
        request.putAll(bad);
        assertThat(call("POST", "/company/jobs", companyA, request).body().get("errors").propertyNames())
            .containsExactlyInAnyOrderElementsOf(bad.keySet());

        Map<String, Object> unknown = job(TODAY.plusDays(5));
        unknown.put("eligibleBranches", List.of("CSE", "XYZ"));
        assertThat(call("POST", "/company/jobs", companyA, unknown).body().get("errors").propertyNames())
            .containsExactly("eligibleBranches");
        assertThat(count("jobs")).isZero();
    }

    @Test
    void theBreakdownExplainsEveryRuleAndApplyingChecksItAgain() {
        saveProfile("POST", 9.0, 2027);
        long id = publish(companyA, strictJob());

        JsonNode missing = eligibility(id);
        assertThat(missing.get("eligible").asBoolean()).isFalse();
        JsonNode tenth = criterion(missing, "TENTH_PERCENTAGE");
        assertThat(tenth.get("required").asString()).isEqualTo("At least 85.00%");
        assertThat(tenth.get("actual").isNull()).isTrue();
        assertThat(tenth.get("passed").asBoolean()).isFalse();
        assertThat(criterion(missing, "CGPA").get("passed").asBoolean()).isTrue();

        Reply refused = call("POST", "/jobs/" + id + "/apply", student, null);
        assertThat(refused.status()).isEqualTo(422);
        assertThat(refused.text("message")).contains("needs your 10th percentage", "Required skills", "active backlogs");
        assertThat(count("applications")).isZero();

        update(complete());
        verifyInSql();
        skills(student, List.of("java", "sql", "Go"));
        JsonNode complete = eligibility(id);
        assertThat(complete.get("eligible").asBoolean()).as(complete.toString()).isTrue();
        assertThat(complete.get("criteria").size()).isEqualTo(9);
        assertThat(call("POST", "/jobs/" + id + "/apply", student, null).status()).isEqualTo(201);

        JsonNode applicant = call("GET", "/company/applications", companyA, null).body().get(0);
        assertThat(applicant.get("tenthPercentage").asDouble()).isEqualTo(91.5);
        assertThat(applicant.get("branchName").asString()).isEqualTo("Computer Science and Engineering");
        assertThat(texts(applicant.get("skills"))).containsExactly("Go", "java", "sql");
    }

    /** Selection alone blocks new applications. There are no offers yet. */
    @Test
    void aSelectedStudentCannotApplyEvenWhenEveryRuleIsMet() {
        saveProfile("POST", 9.0, 2027);
        long first = publishedJob(companyA);
        long second = publishedJob(companyB);
        long application = call("POST", "/jobs/" + first + "/apply", student, null).body().get("id").asLong();
        String path = "/company/applications/" + application;

        call("PATCH", path + "/shortlist", companyA, null);
        assertThat(eligibility(second).get("eligible").asBoolean()).as("shortlisted is not selected").isTrue();

        call("PATCH", path + "/select", companyA, null);
        JsonNode blocked = eligibility(second);
        assertThat(blocked.get("eligible").asBoolean()).isFalse();
        assertThat(criterion(blocked, "CAMPUS_SELECTION").get("passed").asBoolean()).isFalse();
        assertThat(criterion(blocked, "CGPA").get("passed").asBoolean()).isTrue();
        assertThat(call("POST", "/jobs/" + second + "/apply", student, null).status()).isEqualTo(422);
        assertThat(count("applications")).isEqualTo(1);
    }

    @Test
    void longerListsDoNotRunMoreQueries() {
        saveProfile("POST", 9.0, 2027);
        publish(companyA, strictJob());
        long one = queriesFor("/jobs", student);
        for (int i = 0; i < 5; i++) {
            publish(companyA, strictJob());
        }
        assertThat(call("GET", "/jobs", student, null).body().size()).isEqualTo(6);
        assertThat(queriesFor("/jobs", student)).isEqualTo(one);

        long students = queriesFor("/students", tpo);
        eligibleStudent("second");
        eligibleStudent("third");
        assertThat(queriesFor("/students", tpo)).isEqualTo(students);
    }

    // ---------- Helpers ----------

    private long queriesFor(String path, String token) {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        try {
            statistics.clear();
            assertThat(call("GET", path, token, null).status()).isEqualTo(200);
            return statistics.getPrepareStatementCount();
        } finally {
            statistics.setStatisticsEnabled(false);
        }
    }

    private Map<String, Object> complete() {
        Map<String, Object> request = profile("B200001", 9.0, 2027);
        request.putAll(Map.of("degree", "BTECH", "tenthPercentage", 91.5, "preDegreeQualification", "PUC",
            "preDegreePercentage", 88.5, "activeBacklogs", 0, "totalBacklogs", 2));
        return request;
    }

    /** complete() with the skills Java and SQL meets every rule. */
    private Map<String, Object> strictJob() {
        Map<String, Object> request = job(TODAY.plusDays(5));
        request.putAll(Map.of("eligibleBranches", List.of("CSE", "IT"), "minimumTenthPercentage", 85,
            "minimumPreDegreePercentage", 80, "maximumActiveBacklogs", 0, "maximumTotalBacklogs", 2,
            "requiredSkills", List.of("Java", "SQL")));
        return request;
    }

    private long publish(String token, Map<String, Object> request) {
        long id = createJob(token, request);
        assertThat(call("PATCH", "/company/jobs/" + id + "/publish", token, null).status()).isEqualTo(200);
        return id;
    }

    private Reply update(Map<String, Object> request) {
        return call("PUT", "/students/me", student, request);
    }

    private Reply skills(String token, List<String> skills) {
        return call("PUT", "/students/me/skills", token, Map.of("skills", skills));
    }

    private JsonNode eligibility(long jobId) {
        return call("GET", "/jobs/" + jobId, student, null).body().get("eligibility");
    }

    private static JsonNode criterion(JsonNode eligibility, String rule) {
        for (JsonNode criterion : eligibility.get("criteria")) {
            if (criterion.get("rule").asString().equals(rule)) {
                return criterion;
            }
        }
        throw new AssertionError(rule + " is not in " + eligibility);
    }

    private static List<String> texts(JsonNode array) {
        return array.valueStream().map(JsonNode::asString).toList();
    }

    private void verifyInSql() {
        jdbc.update("""
            UPDATE students SET verification_status = 'VERIFIED', reviewed_at = now(),
                reviewed_by = (SELECT id FROM users WHERE email = 'tpo@example.com')""");
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }
}
