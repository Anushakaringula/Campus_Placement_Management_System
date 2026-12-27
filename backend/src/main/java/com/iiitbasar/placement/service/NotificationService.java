package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.NotificationQuery;
import com.iiitbasar.placement.dto.NotificationResponse;
import com.iiitbasar.placement.dto.PageResponse;
import com.iiitbasar.placement.dto.UnreadCountResponse;
import com.iiitbasar.placement.entity.Notification;
import com.iiitbasar.placement.enums.NotificationType;
import com.iiitbasar.placement.repository.NotificationRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Saves notifications inside the transaction of the event they describe, and lets users read
 * their own. It never sends an email itself. For important types it saves a row that
 * NotificationEmailSender picks up later, and that can only happen after the commit.
 */
@Service
public class NotificationService {

    private static final int MAX_TITLE = 150;
    private static final int MAX_MESSAGE = 1000;

    /**
     * One statement for one recipient or a thousand. unnest() turns the arrays of user ids and
     * resource ids into rows. ON CONFLICT skips a user who was already told about a one-time event.
     */
    private static final String INSERT = """
        WITH created AS (
            INSERT INTO notifications (user_id, type, title, message, resource_id, repeatable, created_at)
            SELECT recipient, ?, ?, ?, resource, ?, ?
            FROM unnest(?::bigint[], ?::bigint[]) AS recipients (recipient, resource)
            ON CONFLICT DO NOTHING
            RETURNING id
        )
        INSERT INTO notification_emails (notification_id, next_attempt_at)
        SELECT id, ? FROM created WHERE ?
        """;

    private final NotificationRepository notificationRepository;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    public NotificationService(
            NotificationRepository notificationRepository,
            JdbcTemplate jdbc,
            Clock clock) {

        this.notificationRepository = notificationRepository;
        this.jdbc = jdbc;
        this.clock = clock;
    }


    // For the other services. MANDATORY: the notification must share the transaction of its event.

    @Transactional(propagation = Propagation.MANDATORY)
    public void send(
            NotificationType type,
            Collection<Long> userIds,
            Long resourceId,
            String title,
            String message) {

        sendEach(
            type,
            userIds.stream().distinct().collect(Collectors.toMap(Function.identity(), userId -> resourceId)),
            title, message
        );
    }

    /** The same text for everybody, but each user's link opens an own record: user id -> resource id. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void sendEach(NotificationType type, Map<Long, Long> recipients, String title, String message) {

        if (recipients.isEmpty()) {
            return;
        }

        List<Long> userIds = List.copyOf(recipients.keySet());

        LocalDateTime now = now();

        // JdbcTemplate uses the connection of the current JPA transaction.
        jdbc.update(
            INSERT,
            type.name(), shorten(title, MAX_TITLE), shorten(message, MAX_MESSAGE),
            type.isRepeatable(), now,
            userIds.toArray(Long[]::new), userIds.stream().map(recipients::get).toArray(Long[]::new),
            now, type.isEmailed()
        );
    }


    // Every role: userId always comes from the JWT

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> getOwn(Long userId, NotificationQuery query) {

        PageRequest page = PageRequest.of(query.page(), query.size());

        Page<Notification> found = query.unread()
                ? notificationRepository.findAllByUserIdAndReadAtIsNullOrderByIdDesc(userId, page)
                : notificationRepository.findAllByUserIdOrderByIdDesc(userId, page);

        return PageResponse.of(found, NotificationResponse::of);
    }

    @Transactional(readOnly = true)
    public UnreadCountResponse countUnread(Long userId) {
        return new UnreadCountResponse(notificationRepository.countByUserIdAndReadAtIsNull(userId));
    }

    /** Repeating the request changes nothing. 404 rather than 403 for another user's notification. */
    @Transactional
    public UnreadCountResponse markRead(Long userId, Long id) {

        notificationRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found")
                )
                .markRead(now());

        return countUnread(userId);
    }

    @Transactional
    public UnreadCountResponse markAllRead(Long userId, Long upTo) {

        notificationRepository.markAllRead(userId, upTo == null ? Long.MAX_VALUE : upTo, now());

        return countUnread(userId);
    }


    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private static String shorten(String text, int limit) {
        return text.length() > limit ? text.substring(0, limit - 1) + "…" : text;
    }
}
