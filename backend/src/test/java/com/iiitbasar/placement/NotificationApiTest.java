package com.iiitbasar.placement;

import com.iiitbasar.placement.dto.InterviewRequest;
import com.iiitbasar.placement.enums.InterviewMode;
import com.iiitbasar.placement.enums.NotificationType;
import com.iiitbasar.placement.mail.Mailer;
import com.iiitbasar.placement.service.InterviewService;
import com.iiitbasar.placement.service.JobService;
import com.iiitbasar.placement.service.NotificationEmailSender;
import com.iiitbasar.placement.service.NotificationService;
import jakarta.mail.Message;
import jakarta.mail.internet.MimeMessage;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContext;
import org.springframework.transaction.IllegalTransactionStateException;
import tools.jackson.databind.JsonNode;

import java.io.ByteArrayOutputStream;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Who is notified about what, that it happens once and only after success, and how emails are sent. */
@ExtendWith(OutputCaptureExtension.class)
class NotificationApiTest extends ConcurrencyTestSupport {

    @Autowired
    private FakeMailSender mail;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private NotificationEmailSender emailSender;

    @Autowired
    private Mailer mailer;

    @Autowired
    private Clock clock;

    @Autowired
    private JobService jobService;

    @Autowired
    private InterviewService interviewService;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private ApplicationContext context;

    @BeforeEach
    @AfterEach
    void resetMail() {
        mail.failing = false;
        mail.sent.clear();
    }

    private void ok(Reply reply) {
        assertThat(reply.status()).as(reply.raw()).isBetween(200, 201);
    }

    private Reply list(String token, String query) {
        return call("GET", "/notifications" + query, token, null);
    }

    private static List<JsonNode> items(Reply reply) {
        assertThat(reply.status()).as(reply.raw()).isEqualTo(200);
        JsonNode items = reply.body().get("items");
        return IntStream.range(0, items.size()).mapToObj(items::get).toList();
    }

    /** Newest first. */
    private List<String> types(String token) {
        return items(list(token, "?size=100")).stream().map(item -> item.get("type").asString()).toList();
    }

    private JsonNode newest(String token) {
        return items(list(token, "?size=1")).getFirst();
    }

    private long unread(String token) {
        return call("GET", "/notifications/unread-count", token, null).body().get("unread").asLong();
    }

    private void clear() {
        jdbc.execute("TRUNCATE notifications CASCADE");
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    private long applied() {
        saveProfile("POST", 9.0, 2027);
        Reply reply = call("POST", "/jobs/" + publishedJob(companyA) + "/apply", student, Map.of());
        ok(reply);
        return reply.body().get("id").asLong();
    }

    private Reply decide(long applicationId, String decision) {
        return call("PATCH", "/company/applications/" + applicationId + "/" + decision, companyA, Map.of("reason", "Not a match"));
    }

    private long interview(long application, Map<String, Object> request) {
        Reply reply = call("POST", "/company/applications/" + application + "/interviews", companyA, request);
        ok(reply);
        return reply.body().get("id").asLong();
    }


    // ---------- Who is told what ----------

    @Test
    void studentReview() {
        Map<String, Object> profile = profile("B200001", 9.0, 2027);
        ok(call("POST", "/students/me", student, profile));
        long id = jdbc.queryForObject("SELECT id FROM students", Long.class);

        ok(call("PATCH", "/tpo/students/" + id + "/verify", tpo, profile));
        assertThat(newest(student).get("title").asString()).isEqualTo("Your profile is verified");

        ok(call("PATCH", "/tpo/students/" + id + "/reject", tpo, Map.of("reason", " Check CGPA ")));
        assertThat(newest(student).get("message").asString()).endsWith("Reason: Check CGPA");
        assertThat(newest(student).get("link").asString()).isEqualTo("/student/profile");

        // Both can happen again after a correction.
        ok(call("PUT", "/students/me", student, profile));
        ok(call("PATCH", "/tpo/students/" + id + "/verify", tpo, profile));
        assertThat(types(student)).containsExactly("PROFILE_VERIFIED", "PROFILE_RETURNED", "PROFILE_VERIFIED");
        // The TPO hears about the student's actions, never about the reviews.
        assertThat(types(tpo)).containsExactly("PROFILE_RESUBMITTED", "PROFILE_SUBMITTED");
    }

    @Test
    void thePlacementOfficeIsToldAboutProfilesToReview() {
        register("second@example.com");
        jdbc.update("UPDATE users SET role = 'TPO' WHERE email = 'second@example.com'");
        String secondTpo = login("second@example.com");
        Map<String, Object> profile = profile("B200001", 9.0, 2027);

        ok(call("POST", "/students/me", student, profile));
        assertThat(call("POST", "/students/me", student, profile).status()).isEqualTo(409);
        long id = jdbc.queryForObject("SELECT id FROM students", Long.class);
        // It is waiting already, so editing it is not news.
        profile.put("cgpa", 8.5);
        ok(call("PUT", "/students/me", student, profile));

        for (String token : List.of(tpo, secondTpo)) {
            assertThat(types(token)).containsExactly("PROFILE_SUBMITTED");
            assertThat(newest(token).get("link").asString()).isEqualTo("/tpo/students/" + id);
            assertThat(newest(token).get("message").asString()).contains("(B200001)").doesNotContain("8.5");
        }

        // A correction, saved twice.
        ok(call("PATCH", "/tpo/students/" + id + "/reject", tpo, Map.of("reason", "Check CGPA")));
        ok(call("PUT", "/students/me", student, profile));
        ok(call("PUT", "/students/me", student, profile));
        assertThat(types(tpo)).containsExactly("PROFILE_RESUBMITTED", "PROFILE_SUBMITTED");

        // A verified profile: saved unchanged, refused, and then with a detail that has to be checked.
        ok(call("PATCH", "/tpo/students/" + id + "/verify", tpo, profile));
        ok(call("PUT", "/students/me", student, profile));
        profile.put("cgpa", 9.9);
        assertThat(call("PUT", "/students/me", student, profile).status()).isEqualTo(409);
        assertThat(types(tpo)).hasSize(2);
        profile.put("cgpa", 8.5);
        profile.put("tenthPercentage", 91);
        ok(call("PUT", "/students/me", student, profile));

        assertThat(types(secondTpo)).containsExactly("PROFILE_RESUBMITTED", "PROFILE_RESUBMITTED", "PROFILE_SUBMITTED");
        assertThat(unread(companyA)).isZero();
        assertThat(count("notification_emails")).isEqualTo(1); // Only the returned profile.
    }

    @Test
    void aNewJobReachesOnlyStudentsWhoCanApply() {
        String eligible = eligibleStudent("eligible");
        String lowCgpa = eligibleStudent("lowcgpa");
        saveProfile("PUT", lowCgpa, "lowcgpa", 7.0, 2027);
        String unverified = eligibleStudent("unverified");
        jdbc.update("UPDATE students SET verification_status = 'PENDING', reviewed_at = NULL, reviewed_by = NULL "
            + "WHERE roll_number = 'UNVERIFIED'");
        String selected = eligibleStudent("selected");
        long earlier = publishedJob(companyB);
        long application = call("POST", "/jobs/" + earlier + "/apply", selected, Map.of()).body().get("id").asLong();
        jdbc.update("UPDATE applications SET status = 'SELECTED' WHERE id = ?", application);
        clear();

        long job = publishedJob(companyA);

        assertThat(types(eligible)).containsExactly("JOB_PUBLISHED");
        assertThat(newest(eligible).get("link").asString()).isEqualTo("/student/jobs/" + job);
        for (String token : List.of(lowCgpa, unverified, selected, student, companyA, companyB, tpo)) {
            assertThat(unread(token)).isZero();
        }
        // Never an email for a new job.
        assertThat(count("notification_emails")).isZero();
    }

    @Test
    void applicationsAndDecisions() {
        long id = applied();
        assertThat(types(companyA)).containsExactly("APPLICATION_RECEIVED");
        assertThat(newest(companyA).get("link").asString()).isEqualTo("/company/applications/" + id);
        assertThat(unread(companyB)).isZero();

        ok(decide(id, "shortlist"));
        long round = interview(id, online("Technical"));
        assertThat(newest(student).get("title").asString()).isEqualTo("Interview scheduled: Technical");
        assertThat(newest(student).get("message").asString()).contains("10:30 am IST").doesNotContain("meet.example.com");

        ok(decide(id, "select"));
        // The interview that the selection cancelled is announced too, because the student might travel to it.
        assertThat(types(student)).containsExactly(
            "INTERVIEW_CANCELLED", "APPLICATION_SELECTED", "INTERVIEW_SCHEDULED",
            "APPLICATION_SHORTLISTED", "JOB_PUBLISHED");
        assertThat(types(companyA)).containsExactly("APPLICATION_RECEIVED");
        assertThat(jdbc.queryForObject(
            "SELECT resource_id FROM notifications WHERE type = 'INTERVIEW_CANCELLED'", Long.class)).isEqualTo(round);
    }

    @Test
    void withdrawingTellsTheCompanyOnly() {
        long id = applied();
        ok(decide(id, "shortlist"));
        interview(id, offline("HR"));
        clear();

        ok(call("PATCH", "/students/me/applications/" + id + "/withdraw", student, null));

        assertThat(types(companyA)).containsExactly("APPLICATION_WITHDRAWN");
        assertThat(unread(student)).isZero();
    }

    @Test
    void anInterviewChangeIsAnnouncedOnlyIfSomethingChanged() {
        long application = applied();
        ok(decide(application, "shortlist"));
        long id = interview(application, offline("HR"));
        clear();

        // The same request twice, as after a network problem.
        ok(call("PUT", "/company/interviews/" + id, companyA, offline("HR")));
        assertThat(unread(student)).isZero();

        Map<String, Object> venue = offline("HR");
        venue.put("venue", "Room 99");
        ok(call("PUT", "/company/interviews/" + id, companyA, venue));
        ok(call("PUT", "/company/interviews/" + id, companyA, venue));
        assertThat(types(student)).containsExactly("INTERVIEW_RESCHEDULED");
        assertThat(newest(student).get("message").asString()).contains("still on", "Room 99");

        venue.put("scheduledAt", TODAY.plusDays(4) + "T15:00");
        ok(call("PUT", "/company/interviews/" + id, companyA, venue));
        assertThat(newest(student).get("message").asString()).contains("moved from", "10:30 am IST to", "3:00 pm IST");

        ok(call("PATCH", "/company/interviews/" + id + "/cancel", companyA, null));
        assertThat(call("PATCH", "/company/interviews/" + id + "/cancel", companyA, null).status()).isEqualTo(409);
        assertThat(types(student)).containsExactly(
            "INTERVIEW_CANCELLED", "INTERVIEW_RESCHEDULED", "INTERVIEW_RESCHEDULED");
    }

    @Test
    void bookingRequests() {
        register("second@example.com");
        jdbc.update("UPDATE users SET role = 'TPO' WHERE email = 'second@example.com'");
        String secondTpo = login("second@example.com");
        long slot = createSlot(TODAY.plusDays(8), "09:00", "13:00");

        ok(cancelRequest(companyA, pendingRequest(companyA, slot)));
        // Every member of the placement office is told.
        assertThat(types(tpo)).containsExactly("BOOKING_WITHDRAWN", "BOOKING_REQUESTED");
        assertThat(types(secondTpo)).containsExactly("BOOKING_WITHDRAWN", "BOOKING_REQUESTED");

        ok(reject(pendingRequest(companyA, slot)));
        assertThat(newest(companyA).get("message").asString()).endsWith("Reason: Exams that week");
        long approved = pendingRequest(companyA, slot);
        ok(approve(approved));
        assertThat(approve(approved).status()).isEqualTo(409);

        // Approval creates the drive, but that is one event and one message.
        assertThat(types(companyA)).containsExactly("BOOKING_APPROVED", "BOOKING_REJECTED");
        assertThat(newest(companyA).get("link").asString()).isEqualTo("/company/booking-requests/" + approved);
        assertThat(unread(companyB)).isZero();
    }

    @Test
    void driveChangesReachTheCompanyAndActiveApplicants() {
        long drive = createDrive("Company A");
        assertThat(types(companyA)).containsExactly("DRIVE_SCHEDULED");

        String withdrawn = eligibleStudent("withdrawn");
        String outsider = eligibleStudent("outsider");
        saveProfile("POST", 9.0, 2027);
        for (int i = 0; i < 2; i++) {
            Map<String, Object> request = job(TODAY.plusDays(5));
            request.put("driveId", drive);
            long job = createJob(companyA, request);
            ok(call("PATCH", "/company/jobs/" + job + "/publish", companyA, null));
            ok(call("POST", "/jobs/" + job + "/apply", student, Map.of()));
            if (i == 0) {
                long id = call("POST", "/jobs/" + job + "/apply", withdrawn, Map.of()).body().get("id").asLong();
                ok(call("PATCH", "/students/me/applications/" + id + "/withdraw", withdrawn, null));
            }
        }
        clear();

        ok(rescheduleDrive(drive, createSlot(TODAY.plusDays(9), "10:00", "12:00")));
        ok(call("PATCH", "/tpo/drives/" + drive + "/cancel", tpo, null));

        assertThat(types(companyA)).containsExactly("DRIVE_CANCELLED", "DRIVE_RESCHEDULED");
        // Two applications in the drive, but one message for each event.
        assertThat(types(student)).containsExactly("APPLIED_DRIVE_CANCELLED", "APPLIED_DRIVE_RESCHEDULED");
        assertThat(newest(student).get("link").asString()).isEqualTo("/student/drives/" + drive);
        assertThat(unread(withdrawn)).isZero();
        assertThat(unread(outsider)).isZero();
        // Only the company gets emails.
        assertThat(count("notification_emails")).isEqualTo(2);
    }

    private Reply editDrive(long id, String title, String mode, String venue, int deadlineInDays) {
        Map<String, Object> request = new HashMap<>(Map.of(
            "title", title, "mode", mode, "registrationDeadline", TODAY.plusDays(deadlineInDays).toString()));
        request.put("venue", venue);
        return call("PUT", "/tpo/drives/" + id, tpo, request);
    }

    @Test
    void aNewVenueReachesTheCompanyAndActiveApplicantsOnce() {
        long drive = createDrive("Company A");
        String withdrawn = eligibleStudent("withdrawn");
        String outsider = eligibleStudent("outsider");
        saveProfile("POST", 9.0, 2027);
        for (int i = 0; i < 2; i++) {
            Map<String, Object> request = job(TODAY.plusDays(5));
            request.put("driveId", drive);
            long job = createJob(companyA, request);
            ok(call("PATCH", "/company/jobs/" + job + "/publish", companyA, null));
            ok(call("POST", "/jobs/" + job + "/apply", student, Map.of()));
            if (i == 0) {
                long id = call("POST", "/jobs/" + job + "/apply", withdrawn, Map.of()).body().get("id").asLong();
                ok(call("PATCH", "/students/me/applications/" + id + "/withdraw", withdrawn, null));
            }
        }
        clear();

        // Other details, spaces around the same venue, and a refused edit are no venue change.
        ok(editDrive(drive, "Tech drive", "OFFLINE", "  Main hall ", 4));
        ok(editDrive(drive, "Tech drive", "HYBRID", "Main hall", 4));
        assertThat(editDrive(drive, "Tech drive", "OFFLINE", " ", 4).status()).isEqualTo(400);
        assertThat(count("notifications")).isZero();

        // Title, mode, deadline and venue in one edit, then the same request again.
        ok(editDrive(drive, "Mega drive", "OFFLINE", "Block C", 3));
        ok(editDrive(drive, "Mega drive", "OFFLINE", "Block C", 3));

        assertThat(types(companyA)).containsExactly("DRIVE_VENUE_CHANGED");
        assertThat(newest(companyA).get("link").asString()).isEqualTo("/company/drives/" + drive);
        assertThat(types(student)).containsExactly("APPLIED_DRIVE_VENUE_CHANGED");
        assertThat(newest(student).get("link").asString()).isEqualTo("/student/drives/" + drive);
        assertThat(newest(student).get("message").asString())
            .startsWith("Mega drive of Company A has a new venue: Block C. The previous venue was Main hall.")
            .contains("9:00 am IST");
        for (String token : List.of(withdrawn, outsider, companyB, tpo)) {
            assertThat(unread(token)).isZero();
        }

        // Only the company gets an email.
        assertThat(count("notification_emails")).isEqualTo(1);
        emailSender.sendDue();
        assertThat(mail.sent).hasSize(1);

        ok(editDrive(drive, "Mega drive", "ONLINE", null, 3));
        assertThat(newest(student).get("message").asString()).contains("is now online. The previous venue was Block C.");
        ok(editDrive(drive, "Mega drive", "OFFLINE", "Block D", 3));
        assertThat(newest(student).get("message").asString()).contains("The venue is Block D.");
        assertThat(types(companyA)).hasSize(3).containsOnly("DRIVE_VENUE_CHANGED");
    }


    // ---------- Same transaction, no duplicates ----------

    @Test
    void refusedAndRolledBackActionsNotifyNobody() {
        saveProfile("POST", 9.0, 2027);
        clear();
        long incomplete = createJob(companyA, Map.of("title", "Incomplete"));
        assertThat(call("PATCH", "/company/jobs/" + incomplete + "/publish", companyA, null).status()).isEqualTo(400);

        long job = createJob(companyA, job(TODAY.plusDays(5)));
        assertThatThrownBy(() -> inTransaction(() -> {
            jobService.publishJob(userId("a@example.com"), job);
            assertThat(count("notifications")).isEqualTo(1);
            throw new IllegalStateException("something fails later");
        })).hasMessage("something fails later");

        assertThat(count("notifications")).isZero();
        assertThat(count("notification_emails")).isZero();
    }

    @Test
    void anEmailIsInvisibleToTheSenderUntilTheCommit() {
        long application = applied();
        ok(decide(application, "shortlist"));

        inTransaction(() -> {
            interviewService.schedule(userId("a@example.com"), application, new InterviewRequest(
                "HR", TODAY.plusDays(3).atTime(10, 0), 60, InterviewMode.OFFLINE, "Room 1", null));
            get(threads.submit(emailSender::sendDue));
            assertThat(mail.sent).isEmpty();
        });

        emailSender.sendDue();
        assertThat(mail.sent).hasSize(1);
    }

    @Test
    void theDatabaseKeepsOneTimeEventsUnique() {
        Long user = userId("student@example.com");
        inTransaction(() -> {
            // The same user twice in one call, and the same event in a second call.
            notificationService.send(NotificationType.INTERVIEW_CANCELLED, List.of(user, user), 5L, "a", "b");
            notificationService.send(NotificationType.INTERVIEW_CANCELLED, List.of(user), 5L, "a", "b");
            notificationService.send(NotificationType.INTERVIEW_CANCELLED, List.of(user), 6L, "a", "b");
            notificationService.send(NotificationType.INTERVIEW_RESCHEDULED, List.of(user), 5L, "a", "b");
            notificationService.send(NotificationType.INTERVIEW_RESCHEDULED, List.of(user), 5L, "a", "b");
            notificationService.send(NotificationType.INTERVIEW_RESCHEDULED, List.of(), 5L, "a", "b");
        });
        assertThat(count("notifications")).isEqualTo(4);
        assertThat(count("notification_emails")).isEqualTo(4);
    }

    @Test
    void competingRequestsNotifyOnce() throws Exception {
        long application = applied();
        ok(decide(application, "shortlist"));
        clear();

        List<Integer> statuses = race(6, i -> () -> decide(application, "select").status());

        assertThat(statuses).containsOnlyOnce(200);
        assertThat(types(student)).containsExactly("APPLICATION_SELECTED");
        assertThat(count("notification_emails")).isEqualTo(1);
    }

    @Test
    void sendingNeedsATransaction() {
        assertThatThrownBy(() -> notificationService.send(NotificationType.JOB_PUBLISHED, List.of(1L), 1L, "a", "b"))
            .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void longTextsAreShortened() {
        Map<String, Object> request = online("R".repeat(100));
        long application = applied();
        jdbc.update("UPDATE jobs SET title = ?", "J".repeat(150));
        jdbc.update("UPDATE companies SET company_name = ?", "C".repeat(150));
        ok(decide(application, "shortlist"));
        interview(application, request);
        inTransaction(() -> notificationService.send(NotificationType.JOB_PUBLISHED,
            List.of(userId("tpo@example.com")), 1L, "t".repeat(400), "m".repeat(2000)));

        assertThat(newest(tpo).get("title").asString()).hasSize(150).endsWith("…");
        assertThat(newest(tpo).get("message").asString()).hasSize(1000).endsWith("…");
    }

    @Test
    void moreStudentsDoNotMeanMoreQueries() {
        eligibleStudent("one");
        long first = createJob(companyA, jobWithSkills());
        long second = createJob(companyA, jobWithSkills());
        long few = queriesFor(() -> ok(call("PATCH", "/company/jobs/" + first + "/publish", companyA, null)));

        for (String name : List.of("two", "three", "four", "five")) {
            ok(call("PUT", "/students/me/skills", eligibleStudent(name), Map.of("skills", List.of("Java", "Go"))));
        }

        assertThat(queriesFor(() -> ok(call("PATCH", "/company/jobs/" + second + "/publish", companyA, null))))
            .isEqualTo(few);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications WHERE type = 'JOB_PUBLISHED' AND resource_id = ?",
            Integer.class, second)).isEqualTo(4);
    }

    private Map<String, Object> jobWithSkills() {
        Map<String, Object> request = job(TODAY.plusDays(5));
        request.put("requiredSkills", List.of("Java"));
        return request;
    }

    private long queriesFor(Runnable work) {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        try {
            statistics.clear();
            work.run();
            return statistics.getPrepareStatementCount();
        } finally {
            statistics.setStatisticsEnabled(false);
        }
    }


    // ---------- Reading ----------

    private void sendTo(String email, int howMany) {
        for (int i = 1; i <= howMany; i++) {
            long resource = i;
            inTransaction(() -> notificationService.send(NotificationType.JOB_PUBLISHED,
                List.of(userId(email)), resource, "Title " + resource, "Message"));
        }
    }

    @Test
    void pagesAndTheUnreadFilter() {
        sendTo("student@example.com", 5);
        List<JsonNode> all = items(list(student, ""));
        ok(call("PATCH", "/notifications/" + all.get(1).get("id").asLong() + "/read", student, null));

        assertThat(items(list(student, "?size=2&page=1"))).extracting(item -> item.get("title").asString())
            .containsExactly("Title 3", "Title 2");
        JsonNode page = list(student, "?size=2&unread=true").body();
        assertThat(page.get("totalItems").asLong()).isEqualTo(4);
        assertThat(page.get("totalPages").asInt()).isEqualTo(2);
        assertThat(items(list(student, "?unread=true"))).extracting(item -> item.get("title").asString())
            .containsExactly("Title 5", "Title 3", "Title 2", "Title 1");
        assertThat(all.getFirst().get("createdAt").asString()).startsWith(TODAY.toString());
    }

    @Test
    void markingAsReadIsRepeatableAndKeepsTheFirstTime() {
        sendTo("student@example.com", 2);
        String path = "/notifications/" + newest(student).get("id").asLong() + "/read";

        assertThat(call("PATCH", path, student, null).body().get("unread").asLong()).isEqualTo(1);
        String first = jdbc.queryForObject("SELECT max(read_at)::text FROM notifications", String.class);
        assertThat(call("PATCH", path, student, null).body().get("unread").asLong()).isEqualTo(1);

        assertThat(jdbc.queryForObject("SELECT max(read_at)::text FROM notifications", String.class)).isEqualTo(first);
        assertThat(newest(student).get("read").asBoolean()).isTrue();
    }

    @Test
    void markingAllLeavesNewerOnesAndOtherUsersUnread() {
        sendTo("student@example.com", 3);
        sendTo("a@example.com", 1);
        long seen = items(list(student, "")).get(1).get("id").asLong();

        assertThat(call("PATCH", "/notifications/read-all?upTo=" + seen, student, null).body().get("unread").asLong())
            .isEqualTo(1);
        assertThat(newest(student).get("read").asBoolean()).isFalse();
        assertThat(call("PATCH", "/notifications/read-all", student, null).body().get("unread").asLong()).isZero();
        assertThat(unread(companyA)).isEqualTo(1);
    }

    @Test
    void nobodyReachesAnotherUsersNotifications() {
        sendTo("student@example.com", 1);
        long id = newest(student).get("id").asLong();

        for (String other : List.of(companyA, tpo)) {
            assertThat(items(list(other, "?userId=" + userId("student@example.com")))).isEmpty();
            assertThat(call("PATCH", "/notifications/" + id + "/read", other, null).status()).isEqualTo(404);
        }
        assertThat(unread(student)).isEqualTo(1);

        assertThat(list(null, "").status()).isEqualTo(401);
        assertThat(call("GET", "/notifications/unread-count", null, null).status()).isEqualTo(401);
        assertThat(call("PATCH", "/notifications/read-all", null, null).status()).isEqualTo(401);
        assertThat(call("POST", "/notifications", tpo, Map.of("title", "Fake")).status()).isEqualTo(403);
        assertThat(call("DELETE", "/notifications/" + id, student, null).status()).isEqualTo(403);
    }

    @ParameterizedTest
    @ValueSource(strings = {"?page=-1", "?size=0", "?size=101", "?unread=maybe"})
    void invalidParametersAreRefused(String query) {
        assertThat(list(student, query).status()).isEqualTo(400);
    }


    // ---------- Email ----------

    /** One saved email to the student. */
    private long pendingEmail(String title, String message) {
        inTransaction(() -> notificationService.send(NotificationType.INTERVIEW_RESCHEDULED,
            List.of(userId("student@example.com")), 7L, title, message));
        return jdbc.queryForObject("SELECT max(notification_id) FROM notification_emails", Long.class);
    }

    private Map<String, Object> email(long id) {
        return jdbc.queryForMap("""
            SELECT status, attempts, last_error, sent_at, round(extract(epoch FROM
                next_attempt_at - (now() AT TIME ZONE 'Asia/Kolkata')) / 60)::int AS wait
            FROM notification_emails WHERE notification_id = ?""", id);
    }

    private void makeDue() {
        jdbc.update("UPDATE notification_emails SET next_attempt_at = '2000-01-01' WHERE status = 'PENDING'");
    }


    @Test
    void theEmailHasTheTextAndALinkToThePage() throws Exception {
        pendingEmail("Interview changed:\r\nBcc: x@example.com", "Venue: <b>Room & 1</b>.");
        emailSender.sendDue();

        MimeMessage message = mail.sent.poll();
        assertThat(message.getRecipients(Message.RecipientType.TO)[0].toString()).isEqualTo("student@example.com");
        assertThat(message.getAllRecipients()).hasSize(1);
        assertThat(message.getSubject())
            .isEqualTo("Interview changed: Bcc: x@example.com - Campus Placement Management System");
        message.saveChanges();
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        message.writeTo(raw);
        String everything = raw.toString();
        assertThat(everything).contains("/student/interviews").contains("&lt;b&gt;Room &amp; 1&lt;/b&gt;");
        assertThat(everything).doesNotContainPattern("(?m)^Bcc:");

        // It is sent once, however often the task runs.
        makeDue();
        emailSender.sendDue();
        assertThat(mail.sent).isEmpty();
    }

    @Test
    void aMailFailureDoesNotAffectTheBusinessOperation() {
        mail.failing = true;
        long application = applied();
        ok(decide(application, "shortlist"));
        interview(application, offline("HR"));
        emailSender.sendDue();

        assertThat(count("interviews")).isEqualTo(1);
        assertThat(types(student)).startsWith("INTERVIEW_SCHEDULED");
    }

    @Test
    void retriesWaitLongerEachTimeAndThenStop(CapturedOutput output) {
        long id = pendingEmail("Title", "Private message");
        mail.failing = true;

        for (int wait : List.of(1, 5, 30, 120)) {
            emailSender.sendDue();
            assertThat(email(id)).containsEntry("status", "PENDING").containsEntry("last_error", "MailSendException");
            assertThat((Integer) email(id).get("wait")).isBetween(wait - 1, wait);
            int attempts = (Integer) email(id).get("attempts");
            // Not due yet, so nothing happens.
            emailSender.sendDue();
            assertThat(email(id)).containsEntry("attempts", attempts);
            makeDue();
        }
        emailSender.sendDue();
        assertThat(email(id)).containsEntry("status", "FAILED").containsEntry("attempts", 5);

        mail.failing = false;
        emailSender.sendDue();
        assertThat(mail.sent).isEmpty();
        assertThat(output.getOut()).contains("given up after 5 attempts")
            .doesNotContain("private@example.com", "student@example.com", "Private message");
    }

    @Test
    void aLaterAttemptSucceeds() {
        long id = pendingEmail("Title", "Message");
        mail.failing = true;
        emailSender.sendDue();
        mail.failing = false;
        makeDue();
        emailSender.sendDue();

        assertThat(mail.sent).hasSize(1);
        assertThat(email(id)).containsEntry("status", "SENT").containsEntry("attempts", 2).containsEntry("last_error", null);
    }

    @Test
    void anEmailClaimedBeforeACrashIsSentAgainLater() {
        long id = pendingEmail("Title", "Message");
        // What the row looks like if the application stops after claiming it.
        jdbc.update("UPDATE notification_emails SET attempts = 1, next_attempt_at = (now() AT TIME ZONE 'Asia/Kolkata') "
            + "+ interval '15 minutes'");
        emailSender.sendDue();
        assertThat(mail.sent).isEmpty();

        makeDue();
        emailSender.sendDue();
        assertThat(mail.sent).hasSize(1);
        assertThat(email(id)).containsEntry("status", "SENT");
    }

    @Test
    void oldNewsIsNotSent() {
        long id = pendingEmail("Title", "Message");
        jdbc.update("UPDATE notifications SET created_at = created_at - interval '49 hours'");
        emailSender.sendDue();

        assertThat(mail.sent).isEmpty();
        assertThat(email(id)).containsEntry("status", "FAILED").containsEntry("last_error", "Expired");
        assertThat(unread(student)).isEqualTo(1);
    }

    @Test
    void emailsOverTheDailyLimitWaitForTheNextDay() {
        for (int i = 0; i < 5; i++) {
            pendingEmail("Title " + i, "Message");
        }
        NotificationEmailSender limited = new NotificationEmailSender(jdbc, mailer, clock, 3);

        limited.sendDue();
        limited.sendDue();
        assertThat(mail.sent).hasSize(3);
        assertThat(jdbc.queryForObject(
            "SELECT count(*) FROM notification_emails WHERE status = 'PENDING' AND attempts = 0", Integer.class)).isEqualTo(2);

        jdbc.update("UPDATE notification_emails SET sent_at = sent_at - interval '1 day'");
        limited.sendDue();
        assertThat(mail.sent).hasSize(5);
    }

    @Test
    void severalSendersNeverSendTheSameEmail() throws Exception {
        for (int i = 0; i < 30; i++) {
            pendingEmail("Title " + i, "Message");
        }
        race(6, i -> () -> {
            emailSender.sendDue();
            return 0;
        });
        assertThat(mail.sent).hasSize(30);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification_emails WHERE status = 'SENT' AND attempts = 1",
            Integer.class)).isEqualTo(30);
    }

    @Test
    void testsNeverRunTheBackgroundTask() {
        assertThat(context.getBeanNamesForType(
            com.iiitbasar.placement.config.NotificationEmailWorker.class)).isEmpty();
    }
}
