package com.iiitbasar.placement;

import com.iiitbasar.placement.service.RateLimiter;
import jakarta.mail.Message;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** Registration with a confirmed email address, and the limits for login attempts. */
@ExtendWith(OutputCaptureExtension.class)
class RegistrationApiTest extends ConcurrencyTestSupport {

    private static final String NEW = "new@example.com";
    private static final Pattern LINK =
        Pattern.compile("http://localhost:5173/confirm-registration\\?token=([A-Za-z0-9_-]{43})");

    @Autowired
    private FakeMailSender mail;

    @Autowired
    private RateLimiter rateLimiter;

    @Autowired
    private ThreadPoolTaskExecutor passwordResetExecutor;

    @BeforeEach
    void startClean() {
        ((Map<?, ?>) ReflectionTestUtils.getField(rateLimiter, "windows")).clear();
        mail.sent.clear();
    }

    @AfterEach
    void finishBackgroundWork() {
        mail.failing = false;
        waitForBackgroundWork();
    }

    @Test
    void theAccountExistsOnlyAfterTheAddressIsConfirmed() throws Exception {
        assertThat(apply(" New Student ", "  NEW@example.com".trim()).status()).isEqualTo(200);
        String token = tokenFromEmail();

        assertThat(accounts(NEW)).isZero();
        assertThat(login(NEW, PASSWORD).status()).isEqualTo(401);
        assertThat(jdbc.queryForList("SELECT * FROM pending_registrations").toString()).doesNotContain(token);

        assertThat(confirm(token, PASSWORD).status()).isEqualTo(201);

        Reply login = login(NEW, PASSWORD);
        assertThat(login.status()).isEqualTo(200);
        assertThat(login.body().get("user").get("name").asString()).isEqualTo("New Student");
        assertThat(login.body().get("user").get("role").asString()).isEqualTo("STUDENT");
        assertThat(pending()).isZero();
    }

    @Test
    void aRoleOrPasswordInTheFirstStepIsIgnored() throws Exception {
        call("POST", "/auth/register", null, Map.of(
            "name", "Sneaky", "email", NEW, "password", "first-password", "role", "TPO"));
        Reply confirmed = call("POST", "/auth/register/confirm", null, Map.of(
            "token", tokenFromEmail(), "password", PASSWORD, "role", "TPO"));

        assertThat(confirmed.status()).isEqualTo(201);
        assertThat(login(NEW, "first-password").status()).isEqualTo(401);
        assertThat(login(NEW, PASSWORD).body().get("user").get("role").asString()).isEqualTo("STUDENT");
    }

    @Test
    void anExistingAccountGetsTheSameAnswerAndOnlyAnEmail() throws Exception {
        String unknown = apply("Somebody", NEW).raw();
        tokenFromEmail();

        Reply known = apply("Somebody Else", "student@example.com");
        assertThat(known.status()).isEqualTo(200);
        assertThat(known.raw()).isEqualTo(unknown).doesNotContain("example.com");
        assertThat(contents(nextEmail())).contains("already has an account", "/forgot-password").doesNotContain("token=");

        assertThat(login("student@example.com", PASSWORD).body().get("user").get("name").asString()).isEqualTo("Test User");
    }

    @Test
    void theAnswerDoesNotWaitForTheAccountLookup() throws Exception {
        inTransaction(() -> {
            jdbc.execute("LOCK TABLE pending_registrations");
            assertThat(get(threads.submit(() -> apply("Somebody", NEW))).status()).isEqualTo(200);
            assertThat(mail.sent).isEmpty();
        });
        tokenFromEmail();
    }

    @Test
    void onlyTheNewestLinkWorksAndOnlyOnce() throws Exception {
        apply("First", NEW);
        String first = tokenFromEmail();
        apply("Second", NEW);
        String second = tokenFromEmail();

        assertRefused(confirm(first, PASSWORD), "not valid");
        assertThat(confirm(second, "short").body().get("errors").has("password")).isTrue();
        assertThat(confirm(second, PASSWORD).status()).isEqualTo(201);
        assertRefused(confirm(second, "another-password"), "not valid");
        assertThat(login(NEW, PASSWORD).status()).isEqualTo(200);
    }

    @Test
    void anExpiredLinkIsRefusedAndLaterRemoved() throws Exception {
        apply("Late", NEW);
        String token = tokenFromEmail();
        jdbc.update("""
            UPDATE pending_registrations
            SET created_at = created_at - interval '24 hours', expires_at = expires_at - interval '24 hours'""");

        assertRefused(confirm(token, PASSWORD), "expired");
        assertThat(accounts(NEW)).isZero();

        apply("Other", "other@example.com");
        tokenFromEmail();
        assertThat(pending()).as("only the new one").isEqualTo(1);
    }

    /** The reason for this design: nobody can block the address of a classmate. */
    @Test
    void aPendingRegistrationDoesNotBlockTheImport() throws Exception {
        apply("Impostor", "asha@example.com");
        String token = tokenFromEmail();

        byte[] file = """
            name,email,roll_number,branch,graduation_year,cgpa
            Asha Rao,asha@example.com,IMP001,CSE,2027,8.5
            """.getBytes();
        Reply preview = uploadTo("/tpo/student-imports/preview", tpo, "s.csv", file, Map.of());
        assertThat(preview.body().get("valid").asInt()).as(preview.raw()).isEqualTo(1);
        assertThat(uploadTo("/tpo/student-imports", tpo, "s.csv", file,
            Map.of("fingerprint", preview.text("fingerprint"))).status()).isBetween(200, 201);

        assertRefused(confirm(token, PASSWORD), "already has an account");
        assertThat(login("asha@example.com", PASSWORD).status()).isEqualTo(401);
    }

    @Test
    void onlyOneOfManySimultaneousUsesSucceeds() throws Exception {
        apply("Racer", NEW);
        String token = tokenFromEmail();

        List<Integer> statuses = race(6, i -> () -> confirm(token, "racing-password-" + i).status());

        assertThat(Collections.frequency(statuses, 201)).isEqualTo(1);
        assertThat(Collections.frequency(statuses, 400)).isEqualTo(5);
        assertThat(login(NEW, "racing-password-" + statuses.indexOf(201)).status()).isEqualTo(200);
    }

    @Test
    void invalidRequestsAreExplained() {
        Reply reply = call("POST", "/auth/register", null, Map.of("name", " ", "email", "nonsense"));
        assertThat(reply.status()).isEqualTo(400);
        assertThat(reply.body().get("errors").propertyNames()).contains("name", "email");
        assertRefused(confirm("wrong", PASSWORD), "not valid");
    }

    @Test
    void registrationIsLimitedPerAddressAndPerVisitor() {
        for (int i = 0; i < 3; i++) {
            assertThat(apply("Same", NEW).status()).isEqualTo(200);
        }
        assertThat(apply("Same", NEW).status()).isEqualTo(429);
        for (int i = 0; i < 16; i++) {
            assertThat(apply("Other", "other" + i + "@example.com").status()).isEqualTo(200);
        }
        assertThat(apply("Other", "last@example.com").status()).as("the 21st from here").isEqualTo(429);
    }

    @Test
    void aMailFailureAndTheTokenStayOutOfTheAnswerAndTheLog(CapturedOutput output) throws Exception {
        mail.failing = true;
        assertThat(apply("Unlucky", NEW).status()).isEqualTo(200);
        waitForBackgroundWork();
        assertThat(output).contains("Registration email not sent: MailSendException").doesNotContain("private@example.com");

        mail.failing = false;
        apply("Lucky", NEW);
        String token = tokenFromEmail();
        confirm(token, "secret-password");
        assertThat(output).doesNotContain(token, "secret-password");
    }

    // Login attempts

    @Test
    void wrongPasswordsAreLimitedPerAccount() {
        for (int i = 0; i < 10; i++) {
            assertThat(login("student@example.com", "wrong-" + i).status()).isEqualTo(401);
        }
        assertThat(login("STUDENT@example.com", PASSWORD).status()).as("even the right one now").isEqualTo(429);
        assertThat(login("a@example.com", PASSWORD).status()).as("other accounts still work").isEqualTo(200);
    }

    @Test
    void unknownAddressesAreLimitedInTheSameWay() {
        for (int i = 0; i < 10; i++) {
            assertThat(login("nobody@example.com", "wrong").status()).isEqualTo(401);
        }
        assertThat(login("nobody@example.com", "wrong").status()).isEqualTo(429);
    }

    @Test
    void successfulLoginsAreNotCounted() {
        for (int i = 0; i < 12; i++) {
            assertThat(login("student@example.com", PASSWORD).status()).isEqualTo(200);
        }
    }

    @Test
    void manyAttemptsAtTheSameMomentCannotSlipThrough() throws Exception {
        List<Integer> statuses = race(16, i -> () -> login("student@example.com", "wrong-" + i).status());

        assertThat(Collections.frequency(statuses, 401)).isEqualTo(10);
        assertThat(Collections.frequency(statuses, 429)).isEqualTo(6);
    }


    private Reply apply(String name, String email) {
        return call("POST", "/auth/register", null, Map.of("name", name, "email", email));
    }

    private Reply confirm(String token, String password) {
        return call("POST", "/auth/register/confirm", null, Map.of("token", token, "password", password));
    }

    private String tokenFromEmail() throws Exception {
        String email = contents(nextEmail());
        assertThat(email).as("no button, see Mailer.sendSecretLink").doesNotContain("href");
        Matcher link = LINK.matcher(email);
        assertThat(link.find()).as("a confirmation link").isTrue();
        return link.group(1);
    }

    private MimeMessage nextEmail() throws InterruptedException {
        MimeMessage message = mail.sent.poll(10, TimeUnit.SECONDS);
        assertThat(message).as("an email").isNotNull();
        return message;
    }

    /** Decoded by reading the parts, because the raw message can break a long link into lines. */
    private static String contents(MimeMessage message) throws Exception {
        assertThat(message.getRecipients(Message.RecipientType.TO)).hasSize(1);
        StringBuilder text = new StringBuilder();
        collect(message.getContent(), text);
        return text.toString();
    }

    private static void collect(Object content, StringBuilder text) throws Exception {
        if (content instanceof jakarta.mail.Multipart parts) {
            for (int i = 0; i < parts.getCount(); i++) {
                collect(parts.getBodyPart(i).getContent(), text);
            }
        } else {
            text.append(content);
        }
    }

    private void waitForBackgroundWork() {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (passwordResetExecutor.getActiveCount() > 0 || passwordResetExecutor.getQueueSize() > 0) {
            assertThat(System.nanoTime()).as("background work finished").isLessThan(deadline);
            Thread.onSpinWait();
        }
    }

    private void assertRefused(Reply reply, String reason) {
        assertThat(reply.status()).isEqualTo(400);
        assertThat(reply.text("message")).contains(reason);
        assertThat(reply.body().get("errors").has("token")).isTrue();
    }

    private int accounts(String email) {
        return jdbc.queryForObject("SELECT count(*) FROM users WHERE email = ?", Integer.class, email);
    }

    private int pending() {
        return jdbc.queryForObject("SELECT count(*) FROM pending_registrations", Integer.class);
    }
}
