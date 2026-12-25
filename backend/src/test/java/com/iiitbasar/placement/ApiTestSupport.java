package com.iiitbasar.placement;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Base for end-to-end API tests over real HTTP with real JWTs.
 *
 * They insert rows, so they are skipped unless ISOLATED_TEST_DB=true.
 * scripts/test-isolated.sh sets that and starts a throwaway PostgreSQL.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(FakeMailSender.class)
@EnabledIfEnvironmentVariable(named = "ISOLATED_TEST_DB", matches = "true")
abstract class ApiTestSupport {

    static final String PASSWORD = "password123";
    static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    @Value("${local.server.port}")
    private int port;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    private JsonMapper json;

    private final HttpClient http = HttpClient.newHttpClient();

    /** Slots cannot overlap, so every createDrive() uses its own day. */
    private int nextDriveDay = 10;

    String tpo;
    String companyA;
    String companyB;
    String student;

    @BeforeEach
    void createUsers() {
        // Only scripts/test-isolated.sh creates this table, so a real database is never cleared.
        assertThat(jdbc.queryForObject("SELECT to_regclass('isolated_test_marker')::text", String.class))
            .as("refusing to run against a database not created by test-isolated.sh")
            .isNotNull();

        jdbc.execute("TRUNCATE users, students, companies, jobs, applications CASCADE");

        register("tpo@example.com");
        jdbc.update("UPDATE users SET role = 'TPO' WHERE email = 'tpo@example.com'");
        tpo = login("tpo@example.com");

        assertThat(createCompany("a@example.com", "Company A").status()).isEqualTo(201);
        assertThat(createCompany("b@example.com", "Company B").status()).isEqualTo(201);
        companyA = login("a@example.com");
        companyB = login("b@example.com");

        register("student@example.com");
        student = login("student@example.com");
    }

    record Reply(int status, String raw, JsonNode body) {

        String text(String field) {
            return body.get(field).asString();
        }
    }

    Reply call(String method, String path, String token, Object body) {
        try {
            HttpRequest.Builder request = HttpRequest
                .newBuilder(URI.create("http://localhost:" + port + "/api" + path))
                .header("Content-Type", "application/json")
                .method(method, body == null
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
            if (token != null) {
                request.header("Authorization", "Bearer " + token);
            }
            HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            String raw = response.body();
            return new Reply(response.statusCode(), raw, raw.isBlank() ? null : json.readTree(raw));
        } catch (Exception e) {
            throw new IllegalStateException(method + " " + path, e);
        }
    }

    void register(String email) {
        assertThat(call("POST", "/auth/register", null,
            Map.of("name", "Test User", "email", email, "password", PASSWORD)).status()).isEqualTo(201);
    }

    String login(String email) {
        return login(email, PASSWORD).text("token");
    }

    Reply login(String email, String password) {
        return call("POST", "/auth/login", null, Map.of("email", email, "password", password));
    }

    Reply createCompany(String email, String name) {
        return call("POST", "/tpo/companies", tpo, Map.of(
            "representativeName", "Test Rep", "email", email, "password", PASSWORD, "companyName", name));
    }

    /** Needs CGPA 8.00 and graduation year 2027. */
    Map<String, Object> job(LocalDate deadline) {
        return new HashMap<>(Map.of(
            "title", "Software Engineer", "description", "Build things", "location", "Hyderabad",
            "minimumCgpa", 8.0, "graduationYear", 2027, "salary", 850000,
            "applicationDeadline", deadline.toString()));
    }

    long createJob(String token, Map<String, Object> request) {
        return call("POST", "/company/jobs", token, request).body().get("id").asLong();
    }

    long publishedJob(String token) {
        long id = createJob(token, job(TODAY.plusDays(5)));
        assertThat(call("PATCH", "/company/jobs/" + id + "/publish", token, null).status()).isEqualTo(200);
        return id;
    }

    long companyId(String name) {
        return jdbc.queryForObject("SELECT id FROM companies WHERE company_name = ?", Long.class, name);
    }

    Reply postSlot(LocalDate date, String start, String end) {
        return call("POST", "/tpo/slots", tpo,
            Map.of("startAt", date + "T" + start, "endAt", date + "T" + end));
    }

    long createSlot(LocalDate date, String start, String end) {
        Reply reply = postSlot(date, start, end);
        assertThat(reply.status()).as(reply.raw()).isEqualTo(201);
        return reply.body().get("id").asLong();
    }

    String slotStatus(long id) {
        return jdbc.queryForObject("SELECT status FROM drive_slots WHERE id = ?", String.class, id);
    }

    /** Creates a full-day slot on that date for the drive. */
    Map<String, Object> drive(String company, LocalDate date, LocalDate registrationDeadline) {
        return new HashMap<>(Map.of(
            "companyId", companyId(company), "slotId", createSlot(date, "09:00", "17:00"),
            "registrationDeadline", registrationDeadline.toString(), "mode", "OFFLINE", "venue", " Main hall "));
    }

    /** A scheduled drive that is open for registration. */
    long createDrive(String company) {
        Reply reply = call("POST", "/tpo/drives", tpo,
            drive(company, TODAY.plusDays(nextDriveDay++), TODAY.plusDays(5)));
        assertThat(reply.status()).isEqualTo(201);
        return reply.body().get("id").asLong();
    }

    /** Online, so approving it needs no venue. */
    Map<String, Object> booking(long slotId) {
        return new HashMap<>(Map.of(
            "slotId", slotId, "driveTitle", " Campus drive ", "mode", "ONLINE", "expectedParticipants", 120,
            "registrationDeadline", TODAY.plusDays(2).toString(), "recruitmentRounds", "Test, then interview"));
    }

    Reply requestSlot(String token, long slotId) {
        return call("POST", "/company/booking-requests", token, booking(slotId));
    }

    long pendingRequest(String token, long slotId) {
        Reply reply = requestSlot(token, slotId);
        assertThat(reply.status()).as(reply.raw()).isEqualTo(201);
        return reply.body().get("id").asLong();
    }

    Reply approve(long bookingId) {
        return call("PATCH", "/tpo/booking-requests/" + bookingId + "/approve", tpo,
            Map.of("registrationDeadline", TODAY.plusDays(2).toString()));
    }

    Reply reject(long bookingId) {
        return call("PATCH", "/tpo/booking-requests/" + bookingId + "/reject", tpo,
            Map.of("reason", " Exams that week "));
    }

    Reply cancelRequest(String token, long bookingId) {
        return call("PATCH", "/company/booking-requests/" + bookingId + "/cancel", token, null);
    }

    Reply rescheduleDrive(long driveId, long slotId) {
        return call("PATCH", "/tpo/drives/" + driveId + "/reschedule", tpo,
            Map.of("slotId", slotId, "registrationDeadline", TODAY.plusDays(2).toString()));
    }

    /** A request that was approved. Returns the drive's id. */
    long confirmedDrive(String token, long slotId) {
        Reply reply = approve(pendingRequest(token, slotId));
        assertThat(reply.status()).as(reply.raw()).isEqualTo(200);
        return reply.body().get("drive").get("id").asLong();
    }

    String bookingStatus(long id) {
        return jdbc.queryForObject("SELECT status FROM drive_booking_requests WHERE id = ?", String.class, id);
    }

    Map<String, Object> online(String roundName) {
        return new HashMap<>(Map.of("roundName", roundName, "scheduledAt", TODAY.plusDays(3) + "T10:30",
            "mode", "ONLINE", "meetingLink", " https://meet.example.com/abc "));
    }

    Map<String, Object> offline(String roundName) {
        return new HashMap<>(Map.of("roundName", roundName, "scheduledAt", TODAY.plusDays(3) + "T10:30",
            "mode", "OFFLINE", "venue", "Room 12"));
    }

    /** Moves the interview to a few minutes ago, as if time had passed. Returns the new time. */
    String startNow(long interviewId) {
        LocalDateTime started = LocalDateTime.now(ZoneId.of("Asia/Kolkata")).minusMinutes(5).withSecond(0).withNano(0);
        jdbc.update("UPDATE interviews SET scheduled_at = ? WHERE id = ?", started, interviewId);
        return started.toString();
    }

    void saveProfile(String method, double cgpa, int year) {
        saveProfile(method, student, "B200001", cgpa, year);
    }

    /** Saves the profile and marks it verified in SQL, so tests about jobs can ignore the review step. */
    void saveProfile(String method, String token, String rollNumber, double cgpa, int year) {
        jdbc.update("""
            UPDATE students SET verification_status = 'PENDING',
                reviewed_at = NULL, reviewed_by = NULL, rejection_reason = NULL
            WHERE roll_number = upper(?)""", rollNumber);
        assertThat(call(method, "/students/me", token, profile(rollNumber, cgpa, year)).status()).isBetween(200, 201);
        assertThat(jdbc.update("""
            UPDATE students SET verification_status = 'VERIFIED', reviewed_at = now(),
                reviewed_by = (SELECT id FROM users WHERE email = 'tpo@example.com')
            WHERE roll_number = upper(?)""", rollNumber)).isEqualTo(1);
    }

    Map<String, Object> profile(String rollNumber, double cgpa, int year) {
        return new HashMap<>(Map.of(
            "rollNumber", rollNumber, "branch", "CSE", "graduationYear", year, "cgpa", cgpa));
    }

    /** Registers another student who is eligible for job(). */
    String eligibleStudent(String name) {
        register(name + "@example.com");
        String token = login(name + "@example.com");
        saveProfile("POST", token, name, 9.0, 2027);
        return token;
    }
}
