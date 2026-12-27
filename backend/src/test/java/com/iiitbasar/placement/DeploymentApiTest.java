package com.iiitbasar.placement;

import com.iiitbasar.placement.config.FirstAccounts;
import com.iiitbasar.placement.repository.UserRepository;
import com.iiitbasar.placement.service.CompanyService;
import com.iiitbasar.placement.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.test.context.TestPropertySource;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What matters only on a server: migrations, time zone, CORS, health, the visitor's address and first accounts. */
@TestPropertySource(properties = {
    "app.cors.allowed-origins=https://placement.example.com",
    "app.client-ip-header=CF-Connecting-IP"
})
class DeploymentApiTest extends ApiTestSupport {

    private static final String SITE = "https://placement.example.com";
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserService userService;

    @Autowired
    private CompanyService companyService;

    // Database

    @Test
    void flywayCreatedTheDatabaseFromNothing() {
        assertThat(jdbc.queryForList(
            "SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank", String.class))
            .startsWith("1", "2");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM branches", Integer.class)).isEqualTo(9);
    }

    @Test
    void theDatabaseClockIsIndianWhateverTheComputerUses() {
        assertThat(jdbc.queryForObject("SHOW TimeZone", String.class)).isEqualTo("Asia/Kolkata");

        // A column that the database fills itself.
        LocalDateTime created = jdbc.queryForObject(
            "SELECT created_at FROM users WHERE email = 'student@example.com'", LocalDateTime.class);
        assertThat(created).isCloseTo(LocalDateTime.now(ZoneId.of("Asia/Kolkata")),
            org.assertj.core.api.Assertions.within(2, ChronoUnit.MINUTES));
    }

    // HTTP

    @Test
    void healthIsPublicAndSaysNothingElse() {
        Reply reply = call("GET", "/health", null, null);
        assertThat(reply.status()).isEqualTo(200);
        assertThat(reply.raw()).isEqualTo("{\"status\":\"UP\"}");
    }

    @Test
    void anAddressThatNobodyAllowedIsRefused() {
        assertThat(call("GET", "/users", tpo, null).status()).isEqualTo(403);
        assertThat(call("GET", "/something-new", tpo, null).status()).isEqualTo(403);
        assertThat(call("GET", "/something-new", null, null).status()).isEqualTo(401);
    }

    @Test
    void unexpectedMethodsAndPathsHaveTheUsualErrorFormat() {
        Reply method = call("DELETE", "/tpo/dashboard", tpo, null);
        assertThat(method.status()).isEqualTo(405);
        assertThat(method.text("message")).isEqualTo("Method Not Allowed");
        assertThat(call("GET", "/tpo/nothing-here", tpo, null).status()).isEqualTo(404);
    }

    @Test
    void onlyTheConfiguredWebsiteMayCallTheApi() throws Exception {
        HttpResponse<String> allowed = preflight(SITE);
        assertThat(allowed.statusCode()).isEqualTo(200);
        assertThat(allowed.headers().firstValue("Access-Control-Allow-Origin")).contains(SITE);
        assertThat(allowed.headers().firstValue("Access-Control-Allow-Credentials")).isEmpty();

        for (String other : List.of("https://evil.example.com", "http://placement.example.com",
                "https://placement.example.com.evil.com", "null")) {
            HttpResponse<String> refused = preflight(other);
            assertThat(refused.statusCode()).as(other).isEqualTo(403);
            assertThat(refused.headers().firstValue("Access-Control-Allow-Origin")).isEmpty();
        }
    }

    @Test
    void loginLimitsUseTheAddressFromThePlatformAndNotOneFromTheVisitor() throws Exception {
        for (int i = 0; i < 10; i++) {
            assertThat(wrongLogin("203.0.113.1", "10.0.0." + i)).isEqualTo(401);
        }
        assertThat(wrongLogin("203.0.113.1", "10.0.0.99")).as("a new X-Forwarded-For does not help").isEqualTo(429);
        assertThat(wrongLogin("203.0.113.2", "10.0.0.1")).as("somebody else").isEqualTo(401);
    }

    // Statistics

    @Test
    void theDashboardAndTheAnalyticsAgreeUnderBothPolicies() {
        saveProfile("POST", 9.0, 2027);
        long job = publishedJob(companyA);
        long application = call("POST", "/jobs/" + job + "/apply", student, Map.of()).body().get("id").asLong();
        jdbc.update("UPDATE applications SET status = 'SELECTED' WHERE id = ?", application);

        assertPlaced(false, 1);
        jdbc.update("UPDATE placement_policies SET placement_starts_at = 'OFFER_ACCEPTANCE'");
        assertPlaced(true, 0);
    }

    private void assertPlaced(boolean fromAcceptance, int placed) {
        var dashboard = call("GET", "/tpo/dashboard", tpo, null).body();
        var analytics = call("GET", "/tpo/analytics", tpo, null).body().get("students");

        assertThat(dashboard.get("placedFromAcceptance").asBoolean()).isEqualTo(fromAcceptance);
        assertThat(dashboard.get("placedStudents").asInt()).isEqualTo(placed)
            .isEqualTo(analytics.get("placed").asInt());
        assertThat(dashboard.get("placementPercentage").decimalValue())
            .isEqualByComparingTo(analytics.get("placementRate").decimalValue());
    }

    // First accounts

    @Test
    void theFirstTpoIsCreatedOnlyWhileThereIsNone() {
        firstAccounts("second@example.com", "a-long-password", "").run(null);
        assertThat(userRepository.existsByEmail("second@example.com")).isFalse();

        jdbc.update("DELETE FROM users WHERE role = 'TPO'");
        assertThatThrownBy(() -> firstAccounts("first@example.com", "short", "").run(null))
            .hasMessageContaining("FIRST_TPO_PASSWORD").hasMessageNotContaining("short");
        firstAccounts("first@example.com", "a-long-password", "").run(null);

        assertThat(login("first@example.com", "a-long-password").body().get("user").get("role").asString())
            .isEqualTo("TPO");
    }

    @Test
    void demoAccountsExistOnlyWithAPasswordAndAreNeverPlacementOfficers() {
        firstAccounts("", "", "").run(null);
        assertThat(userRepository.existsByEmail("student@demo.invalid")).isFalse();

        firstAccounts("", "", "a-demo-password").run(null);
        firstAccounts("", "", "another-password").run(null);

        assertThat(login("student@demo.invalid", "a-demo-password").status()).isEqualTo(200);
        String company = login("company@demo.invalid", "a-demo-password").text("token");
        assertThat(call("GET", "/companies/me", company, null).text("companyName")).isEqualTo("Demo Company");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE role = 'TPO'", Integer.class)).isEqualTo(1);
    }

    private FirstAccounts firstAccounts(String email, String password, String demoPassword) {
        return new FirstAccounts(userRepository, userService, companyService, "First Officer", email, password, demoPassword);
    }

    private HttpResponse<String> preflight(String origin) throws Exception {
        return HTTP.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/login"))
            .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
            .header("Origin", origin)
            .header("Access-Control-Request-Method", "POST")
            .header("Access-Control-Request-Headers", "content-type,authorization")
            .build(), HttpResponse.BodyHandlers.ofString());
    }

    private int wrongLogin(String visitor, String claimed) throws Exception {
        return HTTP.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/login"))
            .POST(HttpRequest.BodyPublishers.ofString("{\"email\":\"b@example.com\",\"password\":\"wrong\"}"))
            .header("Content-Type", "application/json")
            .header("CF-Connecting-IP", visitor)
            .header("X-Forwarded-For", claimed)
            .build(), HttpResponse.BodyHandlers.ofString()).statusCode();
    }
}
