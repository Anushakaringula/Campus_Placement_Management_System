package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.entity.Notification;
import com.iiitbasar.placement.enums.NotificationType;

import java.time.LocalDateTime;

/** `link` is the frontend page of the record. */
public record NotificationResponse(
    Long id,
    NotificationType type,
    String title,
    String message,
    String link,
    LocalDateTime createdAt,
    boolean read
) {

    public static NotificationResponse of(Notification notification) {
        return new NotificationResponse(
            notification.getId(),
            notification.getType(),
            notification.getTitle(),
            notification.getMessage(),
            notification.getType().link(notification.getResourceId()),
            notification.getCreatedAt(),
            notification.getReadAt() != null
        );
    }
}
