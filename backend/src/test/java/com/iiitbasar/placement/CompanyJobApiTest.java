package com.iiitbasar.placement;

import com.iiitbasar.placement.dto.CompanyCreateRequest;
import com.iiitbasar.placement.service.CompanyService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Company accounts, job management and student eligibility. */
class CompanyJobApiTest extends ApiTestSupport {

    @Autowired
    private CompanyService companyService;

    // ---------- Companies ----------

    @Test
    void tpoCreatesCompanyWhichCanLogInAndEditItsProfile() {
        Reply created = createCompany(" New@Example.com ".trim(), "New Company");

        assertThat(created.status()).isEqualTo(201);
        assertThat(created.body().get("loginEmail").asString()).isEqualTo("new@example.com");
        assertThat(created.raw()).doesNotContain("password").doesNotContain("$2a$");

        String token = login("new@example.com");
        assertThat(call("GET", "/auth/me", token, null).body().get("role").asString()).isEqualTo("COMPANY");

        Reply updated = call("PUT", "/companies/me", token, Map.of(
            "companyName", "Renamed", "website", "https://example.com", "industry", "  "));
        assertThat(updated.status()).isEqualTo(200);

        JsonNode saved = call("GET", "/companies/me", token, null).body();
        assertThat(saved.get("companyName").asString()).isEqualTo("Renamed");
        assertThat(saved.get("industry").isNull()).isTrue();

        long id = created.body().get("id").asLong();
        assertThat(call("GET", "/tpo/companies/" + id, tpo, null).body().get("companyName").asString())
            .isEqualTo("Renamed");
        assertThat(call("GET", "/tpo/companies", tpo, null).body().size()).isEqualTo(3);
        assertThat(call("GET", "/tpo/companies/999999", tpo, null).status()).isEqualTo(404);
    }

    @Test
    void duplicateLoginEmailIsRejectedIgnoringCase() {
        assertThat(createCompany("A@EXAMPLE.COM", "Copy").status()).isEqualTo(409);
        assertThat(createCompany("student@example.com", "Copy").status()).isEqualTo(409);
    }

    @Test
    void invalidCompanyDetailsReturnFieldMessages() {
        Reply reply = call("POST", "/tpo/companies", tpo, Map.of(
            "representativeName", "", "email", "bad", "password", "short",
            "companyName", "", "website", "javascript:alert(1)"));

        assertThat(reply.status()).isEqualTo(400);
        assertThat(reply.body().get("errors").propertyNames())
            .contains("representativeName", "email", "password", "companyName", "website");
    }

    @Test
    void loginIsRolledBackWhenTheProfileCannotBeSaved() {
        // Calling the service directly skips @Valid, so the database rejects the long name.
        CompanyCreateRequest request = new CompanyCreateRequest(
            "Rep", "rollback@example.com", PASSWORD, "x".repeat(151), null, null, null, null, null);

        assertThatThrownBy(() -> companyService.createCompany(userId("tpo@example.com"), request))
            .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(jdbc.queryForObject(
            "SELECT count(*) FROM users WHERE email = 'rollback@example.com'", Integer.class)).isZero();
    }

    // ---------- Approval: only an account that the TPO created can recruit ----------

    @Test
    void registeringAsACompanyOnlyCreatesAStudentWhoCannotRecruit() {
        assertThat(call("POST", "/auth/register", null, Map.of(
            "name", "Fake Company", "email", "fake@example.com", "role", "COMPANY", "companyName", "Fake")).status())
            .isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM companies", Integer.class)).isEqualTo(2);

        assertThat(call("POST", "/tpo/companies", companyA, Map.of("role", "TPO")).status()).isEqualTo(403);
        assertThat(call("POST", "/company/jobs", student, job(TODAY.plusDays(5))).status()).isEqualTo(403);
    }

    /** The role alone is not enough. Such a row can only come from SQL. */
    @Test
    void aCompanyLoginWithoutACompanyCannotRecruit() {
        long job = publishedJob(companyA);
        long slot = createSlot(TODAY.plusDays(20), "09:00", "12:00");
        register("orphan@example.com");
        jdbc.update("UPDATE users SET role = 'COMPANY' WHERE email = 'orphan@example.com'");
        String orphan = login("orphan@example.com");

        assertThat(call("POST", "/company/jobs", orphan, job(TODAY.plusDays(5))).status()).isEqualTo(404);
        assertThat(call("PATCH", "/company/jobs/" + job + "/close", orphan, null).status()).isEqualTo(404);
        assertThat(requestSlot(orphan, slot).status()).isEqualTo(404);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM jobs", Integer.class)).isEqualTo(1);
        assertThat(slotStatus(slot)).isEqualTo("AVAILABLE");
    }

    // ---------- Access by role ----------

    @Test
    void endpointsRejectWrongRolesAndAnonymousUsers() {
        String[][] rules = {
            // method, path, the only role allowed
            {"GET", "/tpo/companies", "TPO"},
            {"POST", "/tpo/companies", "TPO"},
            {"GET", "/tpo/companies/1", "TPO"},
            {"GET", "/tpo/jobs", "TPO"},
            {"GET", "/companies/me", "COMPANY"},
            {"PUT", "/companies/me", "COMPANY"},
            {"GET", "/company/jobs", "COMPANY"},
            {"POST", "/company/jobs", "COMPANY"},
            {"GET", "/company/jobs/1", "COMPANY"},
            {"PUT", "/company/jobs/1", "COMPANY"},
            {"PATCH", "/company/jobs/1/publish", "COMPANY"},
            {"PATCH", "/company/jobs/1/vacancies", "COMPANY"},
            {"PATCH", "/company/jobs/1/close", "COMPANY"},
            {"GET", "/jobs", "STUDENT"},
            {"GET", "/jobs/1", "STUDENT"},
        };
        Map<String, String> tokens = Map.of("TPO", tpo, "COMPANY", companyA, "STUDENT", student);

        for (String[] rule : rules) {
            String name = rule[0] + " " + rule[1];
            Object body = rule[0].startsWith("P") ? Map.of() : null;

            assertThat(call(rule[0], rule[1], null, body).status()).as(name + " anonymous").isEqualTo(401);

            tokens.forEach((role, token) -> {
                int status = call(rule[0], rule[1], token, body).status();
                if (role.equals(rule[2])) {
                    assertThat(status).as(name + " as " + role).isNotIn(401, 403);
                } else {
                    assertThat(status).as(name + " as " + role).isEqualTo(403);
                }
            });
        }
        assertThat(call("GET", "/companies/1", companyA, null).status()).isEqualTo(403);
        assertThat(call("POST", "/jobs", student, Map.of()).status()).isEqualTo(403);
    }

    // ---------- Job workflow ----------

    @Test
    void jobMovesFromDraftToPublishedToClosedOnly() {
        // Status and company sent by the client must be ignored.
        Map<String, Object> request = job(TODAY.plusDays(5));
        request.put("status", "PUBLISHED");
        request.put("companyId", 999);

        Reply created = call("POST", "/company/jobs", companyA, request);
        assertThat(created.status()).isEqualTo(201);
        assertThat(created.body().get("status").asString()).isEqualTo("DRAFT");
        assertThat(created.body().get("companyName").asString()).isEqualTo("Company A");
        assertThat(created.body().get("createdAt").isNull()).isFalse();

        String path = "/company/jobs/" + created.body().get("id").asLong();
        assertThat(call("PATCH", path + "/close", companyA, null).status()).isEqualTo(409);

        request.put("title", "Edited title");
        Reply edited = call("PUT", path, companyA, request);
        assertThat(edited.body().get("title").asString()).isEqualTo("Edited title");
        assertThat(edited.body().get("status").asString()).isEqualTo("DRAFT");
        assertThat(call("GET", "/jobs", student, null).body().size()).isZero();

        assertThat(call("PATCH", path + "/publish", companyA, null).body().get("status").asString())
            .isEqualTo("PUBLISHED");
        assertThat(call("GET", "/jobs", student, null).body().size()).isEqualTo(1);
        assertThat(call("PUT", path, companyA, request).status()).isEqualTo(409);
        assertThat(call("PATCH", path + "/publish", companyA, null).status()).isEqualTo(409);

        assertThat(call("PATCH", path + "/close", companyA, null).body().get("status").asString())
            .isEqualTo("CLOSED");
        assertThat(call("GET", "/jobs", student, null).body().size()).isZero();
        assertThat(call("PATCH", path + "/publish", companyA, null).status()).isEqualTo(409);

        assertThat(call("GET", "/tpo/jobs", tpo, null).body().get(0).get("status").asString())
            .isEqualTo("CLOSED");
    }

    @Test
    void anotherCompanyCannotSeeOrChangeTheJob() {
        long id = createJob(companyA, job(TODAY.plusDays(5)));
        String path = "/company/jobs/" + id;

        assertThat(call("GET", path, companyB, null).status()).isEqualTo(404);
        assertThat(call("PUT", path, companyB, job(TODAY)).status()).isEqualTo(404);
        assertThat(call("PATCH", path + "/publish", companyB, null).status()).isEqualTo(404);

        call("PATCH", path + "/publish", companyA, null);
        assertThat(call("PATCH", path + "/close", companyB, null).status()).isEqualTo(404);

        assertThat(call("GET", "/company/jobs", companyB, null).body().size()).isZero();
        assertThat(call("GET", path, companyA, null).body().get("status").asString()).isEqualTo("PUBLISHED");
    }

    @Test
    void publishingNeedsEveryRequiredFieldAndAValidDeadline() {
        long bare = createJob(companyA, Map.of("title", "Only a title"));
        Reply reply = call("PATCH", "/company/jobs/" + bare + "/publish", companyA, null);

        assertThat(reply.status()).isEqualTo(400);
        assertThat(reply.body().get("errors").propertyNames())
            .containsExactlyInAnyOrder("description", "location", "salary", "vacancies", "applicationDeadline");

        long late = createJob(companyA, job(TODAY.minusDays(1)));
        assertThat(call("PATCH", "/company/jobs/" + late + "/publish", companyA, null).status()).isEqualTo(400);

        long lastDay = createJob(companyA, job(TODAY));
        assertThat(call("PATCH", "/company/jobs/" + lastDay + "/publish", companyA, null).status()).isEqualTo(200);
    }

    @Test
    void invalidJobValuesAreRejected() {
        Map<String, Object> request = job(TODAY);
        request.putAll(Map.of("title", " ", "minimumCgpa", 10.01, "graduationYears", List.of(2027, 1999), "salary", 100000000));

        Reply reply = call("POST", "/company/jobs", companyA, request);

        assertThat(reply.status()).isEqualTo(400);
        assertThat(reply.body().get("errors").propertyNames())
            .containsExactlyInAnyOrder("title", "minimumCgpa", "graduationYears", "salary");
        request.put("vacancies", 0);
        assertThat(call("POST", "/company/jobs", companyA, request).body().get("errors").has("vacancies")).isTrue();
        request.put("salary", -1);
        assertThat(call("POST", "/company/jobs", companyA, request).status()).isEqualTo(400);
        request.put("applicationDeadline", "2027-02-31");
        assertThat(call("POST", "/company/jobs", companyA, request).status()).isEqualTo(400);
    }

    // ---------- Student discovery ----------

    @Test
    void studentSeesOwnEligibilityOnOpenJobsOnly() {
        long id = createJob(companyA, job(TODAY.plusDays(5)));
        String path = "/jobs/" + id;
        assertThat(call("GET", path, student, null).status()).as("draft hidden").isEqualTo(404);
        call("PATCH", "/company/jobs/" + id + "/publish", companyA, null);

        JsonNode noProfile = call("GET", path, student, null).body().get("eligibility");
        assertThat(noProfile.get("eligible").asBoolean()).isFalse();
        assertThat(noProfile.get("profileComplete").asBoolean()).isFalse();

        saveProfile("POST", 7.5, 2026);
        JsonNode failing = call("GET", path, student, null).body().get("eligibility");
        assertThat(failing.get("eligible").asBoolean()).isFalse();
        assertThat(failing.get("reasons").size()).isEqualTo(2);
        assertThat(failing.get("reasons").get(0).asString()).contains("Minimum CGPA required is 8.00");
        assertThat(failing.get("reasons").get(1).asString()).contains("2027 graduates only");

        saveProfile("PUT", 8.0, 2027);
        JsonNode listed = call("GET", "/jobs", student, null).body().get(0);
        assertThat(listed.get("eligibility").get("eligible").asBoolean()).isTrue();

        // Time passing: the row stays PUBLISHED but the job is no longer available.
        jdbc.update("UPDATE jobs SET application_deadline = ? WHERE id = ?", TODAY.minusDays(1), id);
        assertThat(call("GET", "/jobs", student, null).body().size()).isZero();
        assertThat(call("GET", path, student, null).status()).isEqualTo(404);
        JsonNode owned = call("GET", "/company/jobs/" + id, companyA, null).body();
        assertThat(owned.get("status").asString()).isEqualTo("PUBLISHED");
        assertThat(owned.get("expired").asBoolean()).isTrue();
    }
}
