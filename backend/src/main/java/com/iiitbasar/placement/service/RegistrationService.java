package com.iiitbasar.placement.service;

import com.iiitbasar.placement.enums.Role;
import com.iiitbasar.placement.exception.InvalidFieldsException;
import com.iiitbasar.placement.mail.MailErrors;
import com.iiitbasar.placement.repository.UserRepository;
import com.iiitbasar.placement.security.Tokens;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

/**
 * Public registration in two steps: name and email address first, then the password through a link in an
 * email. The account is created only in the second step. So nobody can take the address of somebody else,
 * and nobody who only typed an address ever knows the password of its account.
 */
@Service
public class RegistrationService {

    private static final Logger log = LoggerFactory.getLogger(RegistrationService.class);

    private record Pending(long id, String name, String email, Instant expiresAt) {
    }

    private final JdbcTemplate jdbc;
    private final UserRepository userRepository;
    private final UserService userService;
    private final RegistrationMailer mailer;
    private final RateLimiter rateLimiter;
    private final ThreadPoolTaskExecutor passwordResetExecutor;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final Duration expiry;
    private final int maxPerEmail;
    private final int maxPerIp;

    public RegistrationService(
            JdbcTemplate jdbc,
            UserRepository userRepository,
            UserService userService,
            RegistrationMailer mailer,
            RateLimiter rateLimiter,
            ThreadPoolTaskExecutor passwordResetExecutor,
            TransactionTemplate transaction,
            Clock clock,
            @Value("${app.registration.expiry-hours}") long expiryHours,
            @Value("${app.registration.max-requests-per-email}") int maxPerEmail,
            @Value("${app.registration.max-requests-per-ip}") int maxPerIp) {

        this.jdbc = jdbc;
        this.userRepository = userRepository;
        this.userService = userService;
        this.mailer = mailer;
        this.rateLimiter = rateLimiter;
        this.passwordResetExecutor = passwordResetExecutor;
        this.transaction = transaction;
        this.clock = clock;
        this.expiry = Duration.ofHours(expiryHours);
        this.maxPerEmail = maxPerEmail;
        this.maxPerIp = maxPerIp;
    }

    /** As in PasswordResetService, neither the answer nor its timing shows if the address has an account. */
    public void request(String name, String rawEmail, String ip) {
        String email = UserService.normalizeEmail(rawEmail);

        rateLimiter.require("register-ip:" + ip, maxPerIp);
        rateLimiter.require("register-email:" + email, maxPerEmail);

        try {
            passwordResetExecutor.execute(() -> prepareAndSend(name.trim(), email));
        } catch (TaskRejectedException e) {
            log.error("Registration dropped: too many are waiting");
        }
    }

    /** Creates the account and uses up the link. Both happen or neither does. */
    @Transactional
    public void confirm(String token, String password, String ip) {
        rateLimiter.require("confirm-ip:" + ip, maxPerIp);

        // The lock makes a second use of the same link wait. It then finds no row.
        Pending pending = jdbc.query(
            "SELECT id, name, email, expires_at FROM pending_registrations WHERE token_hash = ? FOR UPDATE",
            (row, i) -> new Pending(
                row.getLong("id"), row.getString("name"), row.getString("email"),
                row.getTimestamp("expires_at").toInstant()),
            Tokens.hash(token)
        ).stream().findFirst().orElseThrow(() -> badLink(
            "This link is not valid. It may have been used already, or replaced by a newer email."));

        if (!clock.instant().isBefore(pending.expiresAt())) {
            throw badLink("This link has expired. Register again to get a new one.");
        }
        // The placement office can have imported the student since the email was sent.
        if (userRepository.existsByEmail(pending.email())) {
            throw badLink("This address already has an account. Use \"Forgot password?\" to choose its password.");
        }

        userService.createAccount(pending.name(), pending.email(), password, Role.STUDENT);
        jdbc.update("DELETE FROM pending_registrations WHERE id = ?", pending.id());
    }

    /** Runs in the background. The email is sent after the commit, so its link always works. */
    private void prepareAndSend(String name, String email) {
        try {
            String token = Tokens.create();
            boolean registered = Boolean.TRUE.equals(transaction.execute(status -> save(name, email, token)));

            if (registered) {
                mailer.sendAlreadyRegistered(email);
            } else {
                mailer.sendLink(email, token);
            }
        } catch (MailException e) {
            log.error("Registration email not sent: {}", MailErrors.describe(e));
        } catch (RuntimeException e) {
            log.error("Registration failed", e);
        }
    }

    /** Returns true if the address already has an account. */
    private boolean save(String name, String email, String token) {

        Instant now = clock.instant();
        jdbc.update("DELETE FROM pending_registrations WHERE expires_at <= ?", Timestamp.from(now));

        if (userRepository.existsByEmail(email)) {
            return true;
        }

        jdbc.update("""
            INSERT INTO pending_registrations (name, email, token_hash, expires_at, created_at)
            VALUES (?, ?, ?, ?, ?)
            ON CONFLICT (email) DO UPDATE SET name = excluded.name, token_hash = excluded.token_hash,
                expires_at = excluded.expires_at, created_at = excluded.created_at
            """, name, email, Tokens.hash(token), Timestamp.from(now.plus(expiry)), Timestamp.from(now));

        return false;
    }

    /** Reported on the token field, so the page can tell a bad link from a bad password. */
    static InvalidFieldsException badLink(String message) {
        return new InvalidFieldsException(message, Map.of("token", message));
    }
}
