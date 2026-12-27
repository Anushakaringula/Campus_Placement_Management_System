package com.iiitbasar.placement.service;

import com.iiitbasar.placement.entity.PasswordResetToken;
import com.iiitbasar.placement.entity.User;
import com.iiitbasar.placement.exception.InvalidFieldsException;
import com.iiitbasar.placement.mail.MailErrors;
import com.iiitbasar.placement.repository.PasswordResetTokenRepository;
import com.iiitbasar.placement.repository.UserRepository;
import com.iiitbasar.placement.security.Tokens;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.mail.MailException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

/**
 * Password reset by email.
 *
 * Issuing and using a token both lock the user row first, so everything for one user runs one
 * after another. That is why a token cannot be used twice and only the newest link works.
 */
@Service
public class PasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

    private record Issued(Long userId, String email, String token) {
    }

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final UserService userService;
    private final PasswordResetMailer mailer;
    private final RateLimiter rateLimiter;
    private final ThreadPoolTaskExecutor passwordResetExecutor;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final Duration expiry;
    private final int maxPerEmail;
    private final int maxPerIp;

    public PasswordResetService(
            UserRepository userRepository,
            PasswordResetTokenRepository tokenRepository,
            UserService userService,
            PasswordResetMailer mailer,
            RateLimiter rateLimiter,
            ThreadPoolTaskExecutor passwordResetExecutor,
            TransactionTemplate transaction,
            Clock clock,
            @Value("${app.password-reset.expiry-minutes}") long expiryMinutes,
            @Value("${app.password-reset.max-requests-per-email}") int maxPerEmail,
            @Value("${app.password-reset.max-requests-per-ip}") int maxPerIp) {

        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.userService = userService;
        this.mailer = mailer;
        this.rateLimiter = rateLimiter;
        this.passwordResetExecutor = passwordResetExecutor;
        this.transaction = transaction;
        this.clock = clock;
        this.expiry = Duration.ofMinutes(expiryMinutes);
        this.maxPerEmail = maxPerEmail;
        this.maxPerIp = maxPerIp;
    }

    /**
     * Behaves the same for every address. The limits count the address that was typed, whether or
     * not it has an account, and the account is looked up only in the background. So neither the
     * response nor its timing shows if the account exists.
     */
    public void requestReset(String rawEmail, String ip) {
        String email = UserService.normalizeEmail(rawEmail);

        rateLimiter.require("forgot-ip:" + ip, maxPerIp);
        rateLimiter.require("forgot-email:" + email, maxPerEmail);

        try {
            passwordResetExecutor.execute(() -> issueAndSend(email));
        } catch (TaskRejectedException e) {
            log.error("Password reset request dropped: too many are waiting");
        }
    }

    /** Changes the password and uses up the token. Both happen or neither does. */
    @Transactional
    public void resetPassword(String token, String newPassword, String ip) {
        rateLimiter.require("reset-ip:" + ip, maxPerIp);

        String hash = Tokens.hash(token);
        Long userId = tokenRepository.findUserIdByTokenHash(hash)
            .orElseThrow(PasswordResetService::invalidLink);

        User user = userRepository.lockById(userId)
            .orElseThrow(PasswordResetService::invalidLink);

        // Read after locking: another request may have used or replaced the token meanwhile.
        PasswordResetToken resetToken = tokenRepository.findByTokenHash(hash)
            .orElseThrow(PasswordResetService::invalidLink);

        Instant now = clock.instant();
        if (resetToken.isUsed()) {
            throw badLink("This reset link has already been used. Request a new one.");
        }
        if (resetToken.isExpired(now)) {
            throw badLink("This reset link has expired. Request a new one.");
        }

        user.setPassword(userService.hashPassword(newPassword));
        resetToken.markUsed(now);
        tokenRepository.deleteUnused(userId);
    }

    /** Runs in the background. The email is sent after the commit, so no lock is held while the mail service is slow. */
    private void issueAndSend(String email) {
        try {
            Optional<Issued> issued = transaction.execute(status -> issue(email));
            issued.ifPresent(this::send);
        } catch (RuntimeException e) {
            log.error("Password reset request failed", e);
        }
    }

    private Optional<Issued> issue(String email) {
        return userRepository.lockByEmail(email).map(user -> {
            tokenRepository.deleteUnused(user.getId());

            String token = Tokens.create();

            Instant now = clock.instant();
            tokenRepository.save(new PasswordResetToken(user, Tokens.hash(token), now, now.plus(expiry)));
            return new Issued(user.getId(), user.getEmail(), token);
        });
    }

    /** Logs only the kind of failure, because mail errors can contain addresses and message contents. */
    private void send(Issued issued) {
        try {
            mailer.send(issued.email(), issued.token());
        } catch (MailException e) {
            log.error("Reset email for user {} not sent: {}", issued.userId(), MailErrors.describe(e));
        }
    }

    private static InvalidFieldsException invalidLink() {
        return badLink("This reset link is not valid. If you requested more than one, use the newest email.");
    }

    /** Reported on the token field, so the page can tell a bad link from a bad password. */
    private static InvalidFieldsException badLink(String message) {
        return new InvalidFieldsException(message, Map.of("token", message));
    }
}
