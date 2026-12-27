package com.iiitbasar.placement;

import com.iiitbasar.placement.service.PasswordResetService;
import com.iiitbasar.placement.service.RateLimiter;
import jakarta.mail.BodyPart;
import jakarta.mail.Message;
import jakarta.mail.Multipart;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** The whole reset flow over HTTP, with a fake mail sender. */
@ExtendWith(OutputCaptureExtension.class)
class PasswordResetApiTest extends ConcurrencyTestSupport {

    private static final String EMAIL = "student@example.com";
    private static final String NEW_PASSWORD = "new-password-1";
    private static final Pattern LINK =
        Pattern.compile("http://localhost:5173/reset-password\\?token=([A-Za-z0-9_-]+)");

    @Autowired
    private FakeMailSender mail;

    @Autowired
    private RateLimiter rateLimiter;

    @Autowired
    private PasswordResetService passwordResetService;

    @Autowired
    private ThreadPoolTaskExecutor passwordResetExecutor;

    @BeforeEach
    void startClean() {
        ((Map<?, ?>) ReflectionTestUtils.getField(rateLimiter, "windows")).clear();
        mail.sent.clear();
    }

    /** Nothing may still be working in the background when the next test clears the tables. */
    @AfterEach
    void finishBackgroundWork() {
        mail.failing = false;
        waitForBackgroundWork();
    }

    // Requesting a link

    @ParameterizedTest
    @CsvSource({
        "student@example.com, /students/me/applications",
        "a@example.com, /company/dashboard",
        "tpo@example.com, /tpo/dashboard"
    })
    void everyRoleCanResetTheirPassword(String email, String ownPage) {
        assertThat(forgot("  " + email.toUpperCase() + " ").status()).as("spaces are not an email").isEqualTo(400);
        assertThat(forgot(email.toUpperCase()).status()).isEqualTo(200);

        assertThat(reset(tokenFromEmail(email), NEW_PASSWORD).status()).isEqualTo(200);

        assertThat(login(email, PASSWORD).status()).isEqualTo(401);
        Reply login = login(email, NEW_PASSWORD);
        assertThat(login.status()).isEqualTo(200);
        assertThat(call("GET", ownPage, login.text("token"), null).status()).isEqualTo(200);
    }

    @Test
    void anUnknownEmailGetsTheSameAnswerButNoEmail() {
        Reply unknown = forgot("nobody@example.com");
        Reply known = forgot(EMAIL);

        assertThat(unknown.status()).isEqualTo(200).isEqualTo(known.status());
        assertThat(unknown.raw()).isEqualTo(known.raw()).doesNotContain("example.com");

        waitForBackgroundWork();
        assertThat(mail.sent).hasSize(1);
        assertThat(tokens("true")).isEqualTo(1);
    }

    @Test
    void theAnswerDoesNotWaitForTheAccountLookup() {
        // The account's row is locked, so an answer that depended on it would be stuck here.
        inTransaction(() -> {
            jdbc.queryForList("SELECT id FROM users WHERE email = ? FOR UPDATE", EMAIL);
            assertThat(get(threads.submit(() -> forgot(EMAIL))).status()).isEqualTo(200);
            assertThat(mail.sent).isEmpty();
        });
        tokenFromEmail(EMAIL);
    }

    @Test
    void theEmailExplainsTheLinkAndContainsNoPassword() throws Exception {
        forgot(EMAIL);
        MimeMessage message = nextEmail();

        assertThat(message.getSubject()).contains("Campus Placement Management System");
        assertThat(bodies(message)).hasSize(2).allSatisfy(body -> assertThat(body)
            .contains("Campus Placement Management System", "expires in 15 minutes", "ignore this email")
            .containsPattern(LINK)
            .doesNotContain(PASSWORD, "$2a$"));
    }

    @Test
    void onlyTheHashOfARandomTokenIsStored() throws Exception {
        String token = requestToken();
        assertThat(Base64.getUrlDecoder().decode(token)).hasSize(32);

        Map<String, Object> row = jdbc.queryForMap("SELECT * FROM password_reset_tokens");
        assertThat(row.get("token_hash")).isEqualTo(HexFormat.of().formatHex(
            MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8))));
        assertThat(row.values().toString()).doesNotContain(token);
        assertThat(jdbc.queryForObject(
            "SELECT expires_at - created_at = interval '15 minutes' FROM password_reset_tokens", Boolean.class)).isTrue();

        assertThat(requestToken()).isNotEqualTo(token);
    }

    @Test
    void aNewLinkReplacesTheOldOne() {
        String first = requestToken();
        String second = requestToken();

        assertRefused(reset(first, NEW_PASSWORD), "not valid");
        assertThat(tokens("used_at IS NULL")).isEqualTo(1);
        assertThat(reset(second, NEW_PASSWORD).status()).isEqualTo(200);
    }

    // Using a link

    @Test
    void aLinkWorksOnlyOnce() {
        String token = requestToken();
        assertThat(reset(token, NEW_PASSWORD).status()).isEqualTo(200);

        assertRefused(reset(token, "another-password"), "already been used");
        assertThat(login(EMAIL, NEW_PASSWORD).status()).isEqualTo(200);
        assertThat(tokens("used_at IS NOT NULL")).isEqualTo(1);
    }

    @Test
    void anExpiredLinkIsRefused() {
        String token = requestToken();
        jdbc.update("""
            UPDATE password_reset_tokens
            SET created_at = created_at - interval '15 minutes', expires_at = expires_at - interval '15 minutes'""");

        assertRefused(reset(token, NEW_PASSWORD), "expired");
        assertThat(login(EMAIL, PASSWORD).status()).isEqualTo(200);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "wrong", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"})
    void anInvalidLinkIsRefused(String token) {
        Reply reply = reset(token, NEW_PASSWORD);
        assertThat(reply.status()).isEqualTo(400);
        assertThat(reply.body().get("errors").has("token")).isTrue();
    }

    @Test
    void theStoredHashItselfIsNotAValidToken() {
        requestToken();
        String hash = jdbc.queryForObject("SELECT token_hash FROM password_reset_tokens", String.class);
        assertRefused(reset(hash, NEW_PASSWORD), "not valid");
    }

    @Test
    void anInvalidPasswordDoesNotUseUpTheLink() {
        String token = requestToken();

        for (String password : List.of("", "short", "x".repeat(65))) {
            Reply reply = reset(token, password);
            assertThat(reply.status()).isEqualTo(400);
            assertThat(reply.body().get("errors").has("password")).isTrue();
        }
        // 60 characters but 120 bytes, which BCrypt cannot hash.
        assertThat(reset(token, "é".repeat(60)).status()).isEqualTo(400);

        assertThat(reset(token, NEW_PASSWORD).status()).isEqualTo(200);
    }

    // Sessions

    @Test
    void aResetEndsTheUsersSessionsButNobodyElses() {
        assertThat(call("GET", "/auth/me", student, null).status()).isEqualTo(200);

        assertThat(reset(requestToken(), NEW_PASSWORD).status()).isEqualTo(200);

        assertThat(call("GET", "/auth/me", student, null).status()).isEqualTo(401);
        assertThat(call("GET", "/auth/me", companyA, null).status()).isEqualTo(200);
        String fresh = login(EMAIL, NEW_PASSWORD).text("token");
        assertThat(call("GET", "/auth/me", fresh, null).status()).isEqualTo(200);
    }

    @Test
    void requestingALinkDoesNotEndSessions() {
        requestToken();
        assertThat(call("GET", "/auth/me", student, null).status()).isEqualTo(200);
    }

    // Two requests at once

    @Test
    void aSecondUseWaitsForTheFirstAndIsThenRefused() {
        String token = requestToken();

        Reply second = whileHolding(
            () -> passwordResetService.resetPassword(token, NEW_PASSWORD, "test"),
            () -> reset(token, "another-password"));

        assertRefused(second, "already been used");
        assertThat(login(EMAIL, NEW_PASSWORD).status()).isEqualTo(200);
    }

    @Test
    void onlyOneOfManySimultaneousUsesSucceeds() throws Exception {
        String token = requestToken();

        List<Integer> statuses = race(8, i -> () -> reset(token, "racing-password-" + i).status());

        assertThat(Collections.frequency(statuses, 200)).isEqualTo(1);
        assertThat(Collections.frequency(statuses, 400)).isEqualTo(7);
        assertThat(login(EMAIL, "racing-password-" + statuses.indexOf(200)).status()).isEqualTo(200);
    }

    @Test
    void simultaneousRequestsLeaveOneUsableLink() throws Exception {
        assertThat(race(3, i -> () -> forgot(EMAIL).status())).containsOnly(200);
        waitForBackgroundWork();

        assertThat(mail.sent).hasSize(3);
        assertThat(tokens("used_at IS NULL")).isEqualTo(1);
    }

    // Rate limits

    @Test
    void eachAddressIsLimitedWhetherOrNotItHasAnAccount() {
        for (String email : List.of(EMAIL, "nobody@example.com")) {
            for (int i = 0; i < 3; i++) {
                assertThat(forgot(email).status()).isEqualTo(200);
            }
            assertThat(forgot(email.toUpperCase()).status()).isEqualTo(429);
        }
        waitForBackgroundWork();
        assertThat(mail.sent).hasSize(3);
    }

    @Test
    void eachIpIsLimitedForBothSteps() {
        for (int i = 0; i < 20; i++) {
            assertThat(forgot("nobody" + i + "@example.com").status()).isEqualTo(200);
            assertThat(reset("wrong", NEW_PASSWORD).status()).isEqualTo(400);
        }
        assertThat(forgot("someone@example.com").status()).isEqualTo(429);
        assertThat(reset("wrong", NEW_PASSWORD).status()).isEqualTo(429);
    }

    // Mail failure and logging

    @Test
    void aMailFailureIsLoggedButNotRevealed(CapturedOutput output) {
        String answer = forgot("nobody@example.com").raw();
        mail.failing = true;
        Reply failed = forgot(EMAIL);
        waitForBackgroundWork();

        assertThat(failed.status()).isEqualTo(200);
        assertThat(failed.raw()).isEqualTo(answer);
        assertThat(output).contains("Reset email for user " + userId(EMAIL) + " not sent: MailSendException")
            .doesNotContain("private@example.com");

        mail.failing = false;
        assertThat(reset(requestToken(), NEW_PASSWORD).status()).isEqualTo(200);
    }

    @Test
    void tokensAndPasswordsAreNotLogged(CapturedOutput output) {
        String token = requestToken();
        reset(token, "short");
        reset(token, NEW_PASSWORD);
        reset(token, NEW_PASSWORD);

        assertThat(output).doesNotContain(token, NEW_PASSWORD);
    }


    private Reply forgot(String email) {
        return call("POST", "/auth/forgot-password", null, Map.of("email", email));
    }

    private Reply reset(String token, String password) {
        return call("POST", "/auth/reset-password", null, Map.of("token", token, "password", password));
    }

    private String requestToken() {
        assertThat(forgot(EMAIL).status()).isEqualTo(200);
        return tokenFromEmail(EMAIL);
    }

    private String tokenFromEmail(String recipient) {
        try {
            MimeMessage message = nextEmail();
            assertThat(message.getRecipients(Message.RecipientType.TO)[0]).hasToString(recipient);
            assertThat(bodies(message).toString()).as("no button, see Mailer.sendSecretLink").doesNotContain("href");
            Matcher link = LINK.matcher(bodies(message).getFirst());
            assertThat(link.find()).isTrue();
            return link.group(1);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private MimeMessage nextEmail() throws InterruptedException {
        MimeMessage message = mail.sent.poll(10, TimeUnit.SECONDS);
        assertThat(message).as("a reset email").isNotNull();
        return message;
    }

    /** The plain text version, then the HTML version. */
    private List<String> bodies(MimeMessage message) throws Exception {
        List<String> found = new java.util.ArrayList<>();
        collect((Multipart) message.getContent(), found);
        return found;
    }

    private void collect(Multipart parts, List<String> found) throws Exception {
        for (int i = 0; i < parts.getCount(); i++) {
            BodyPart part = parts.getBodyPart(i);
            if (part.getContent() instanceof Multipart nested) {
                collect(nested, found);
            } else {
                found.add((String) part.getContent());
            }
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

    private int tokens(String condition) {
        return jdbc.queryForObject("SELECT count(*) FROM password_reset_tokens WHERE " + condition, Integer.class);
    }
}
