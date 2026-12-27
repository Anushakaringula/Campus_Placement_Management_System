package com.iiitbasar.placement.service;

import com.iiitbasar.placement.enums.NotificationType;
import com.iiitbasar.placement.mail.MailErrors;
import com.iiitbasar.placement.mail.Mailer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Sends the emails that NotificationService saved. It reads them from the database, so it sees
 * only committed events, and a restart loses nothing.
 *
 * An email is claimed first, sent without any transaction or lock, and then marked. If the
 * application stops between sending and marking, the email is sent again when the claim ends.
 * So an email is sent at least once, and a rare duplicate is possible.
 *
 * JdbcTemplate instead of JPA: the queries need SKIP LOCKED and RETURNING, and they run every few seconds, so
 * they should not fill the console with Hibernate's SQL output.
 */
@Service
public class NotificationEmailSender {

    private static final Logger log = LoggerFactory.getLogger(NotificationEmailSender.class);

    private static final int BATCH = 10;

    /** Longer than a batch can take, even if the mail server times out for every email. */
    private static final Duration CLAIM = Duration.ofMinutes(15);

    /** The waiting time after each failure. After the last one the email is given up: 5 attempts in about 2.6 hours. */
    static final List<Duration> RETRY_DELAYS = List.of(
        Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(30), Duration.ofHours(2)
    );

    /**
     * After a long outage, old news would only confuse people. The notification itself stays. Longer than
     * a day, because emails over the daily limit wait for the next one.
     */
    static final Duration MAX_AGE = Duration.ofHours(48);

    /** SKIP LOCKED: a second copy of the backend takes other rows instead of waiting for these. */
    private static final String CLAIM_DUE = """
        WITH due AS (
            SELECT notification_id FROM notification_emails
            WHERE status = 'PENDING' AND next_attempt_at <= ?
            ORDER BY next_attempt_at, notification_id
            LIMIT ?
            FOR UPDATE SKIP LOCKED
        ), claimed AS (
            UPDATE notification_emails e
            SET attempts = e.attempts + 1, next_attempt_at = ?
            FROM due WHERE e.notification_id = due.notification_id
            RETURNING e.notification_id, e.attempts
        )
        SELECT n.id, c.attempts, u.email, n.type, n.title, n.message, n.resource_id, n.created_at
        FROM claimed c
        JOIN notifications n ON n.id = c.notification_id
        JOIN users u ON u.id = n.user_id
        ORDER BY n.id
        """;

    private record Due(
            long id, int attempts, String address, NotificationType type,
            String title, String message, long resourceId, LocalDateTime createdAt) {
    }

    private final JdbcTemplate jdbc;
    private final Mailer mailer;
    private final Clock clock;
    private final int dailyLimit;

    /** @param dailyLimit emails in one day, 0 for no limit. It keeps some of a free plan for account emails */
    public NotificationEmailSender(
            JdbcTemplate jdbc,
            Mailer mailer,
            Clock clock,
            @Value("${app.notifications.email.daily-limit}") int dailyLimit) {

        this.jdbc = jdbc;
        this.mailer = mailer;
        this.clock = clock;
        this.dailyLimit = dailyLimit;
    }

    public void sendDue() {

        LocalDateTime now = now();
        int free = freeToday(now);

        if (free <= 0) {
            return;
        }

        List<Due> batch = jdbc.query(
            CLAIM_DUE,
            (row, i) -> new Due(
                row.getLong("id"), row.getInt("attempts"), row.getString("email"),
                NotificationType.valueOf(row.getString("type")), row.getString("title"),
                row.getString("message"), row.getLong("resource_id"),
                row.getObject("created_at", LocalDateTime.class)
            ),
            now, Math.min(BATCH, free), now.plus(CLAIM)
        );

        batch.forEach(this::send);
    }

    /** Over the limit the emails stay in the table and go out on the next day. */
    private int freeToday(LocalDateTime now) {

        if (dailyLimit <= 0) {
            return BATCH;
        }

        return dailyLimit - jdbc.queryForObject(
            "SELECT count(*) FROM notification_emails WHERE sent_at >= ?",
            Integer.class, now.toLocalDate().atStartOfDay()
        );
    }

    private void send(Due email) {

        if (email.createdAt().isBefore(now().minus(MAX_AGE))) {
            giveUp(email, "Expired");
            return;
        }

        try {
            mailer.send(
                email.address(), email.title(), email.message(),
                "Open the application", email.type().link(email.resourceId()),
                "Sent automatically. The application always shows the latest details."
            );
        } catch (RuntimeException e) {
            failed(email, e);
            return;
        }

        jdbc.update(
            "UPDATE notification_emails SET status = 'SENT', sent_at = ?, last_error = NULL WHERE notification_id = ?",
            now(), email.id()
        );
    }

    /** Logs only the kind of error, because mail errors can contain addresses and message contents. */
    private void failed(Due email, RuntimeException error) {

        String kind = error.getClass().getSimpleName();

        if (error instanceof MailAuthenticationException) {
            log.error("Notification emails: {}", MailErrors.describe(error));
        }

        if (email.attempts() > RETRY_DELAYS.size()) {
            giveUp(email, kind);
            return;
        }

        Duration delay = RETRY_DELAYS.get(email.attempts() - 1);

        log.warn("Email for notification {} not sent: {}. Attempt {}, next in {} minutes",
            email.id(), kind, email.attempts(), delay.toMinutes());

        jdbc.update(
            "UPDATE notification_emails SET next_attempt_at = ?, last_error = ? WHERE notification_id = ?",
            now().plus(delay), kind, email.id()
        );
    }

    private void giveUp(Due email, String reason) {

        log.error("Email for notification {} given up after {} attempts: {}",
            email.id(), email.attempts(), reason);

        jdbc.update(
            "UPDATE notification_emails SET status = 'FAILED', last_error = ? WHERE notification_id = ?",
            reason, email.id()
        );
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
