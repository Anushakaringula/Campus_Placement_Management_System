package com.iiitbasar.placement.entity;

import com.iiitbasar.placement.enums.NotificationType;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * One message for one user. NotificationService inserts the rows with SQL, many at a time, so
 * this class is only for reading them and marking them as read.
 */
@Entity
@Table(name = "notifications")
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 50)
    private NotificationType type;

    @Column(nullable = false, updatable = false, length = 150)
    private String title;

    @Column(nullable = false, updatable = false, length = 1000)
    private String message;

    @Column(name = "resource_id", nullable = false, updatable = false)
    private Long resourceId;

    @Column(nullable = false, updatable = false)
    private boolean repeatable;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /** Null while unread. */
    @Column(name = "read_at")
    private LocalDateTime readAt;

    protected Notification() {
    }

    /** Reading it again keeps the first time. */
    public void markRead(LocalDateTime now) {
        if (readAt == null) {
            readAt = now;
        }
    }

    public Long getId() {
        return id;
    }

    public NotificationType getType() {
        return type;
    }

    public String getTitle() {
        return title;
    }

    public String getMessage() {
        return message;
    }

    public Long getResourceId() {
        return resourceId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getReadAt() {
        return readAt;
    }
}
