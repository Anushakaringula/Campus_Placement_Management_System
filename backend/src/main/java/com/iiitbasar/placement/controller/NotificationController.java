package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.NotificationQuery;
import com.iiitbasar.placement.dto.NotificationResponse;
import com.iiitbasar.placement.dto.PageResponse;
import com.iiitbasar.placement.dto.UnreadCountResponse;
import com.iiitbasar.placement.service.NotificationService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** The same for every role. The owner always comes from the token, so there is no user id to change. */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public PageResponse<NotificationResponse> getOwn(
            @AuthenticationPrincipal Jwt jwt,
            @Valid NotificationQuery query) {

        return notificationService.getOwn(userId(jwt), query);
    }

    /** Called every 30 seconds by each open page, so it is one small index lookup. */
    @GetMapping("/unread-count")
    public UnreadCountResponse countUnread(@AuthenticationPrincipal Jwt jwt) {
        return notificationService.countUnread(userId(jwt));
    }

    @PatchMapping("/{id}/read")
    public UnreadCountResponse markRead(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return notificationService.markRead(userId(jwt), id);
    }

    /** `upTo` is the newest notification the user has seen. */
    @PatchMapping("/read-all")
    public UnreadCountResponse markAllRead(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) Long upTo) {

        return notificationService.markAllRead(userId(jwt), upTo);
    }

    private static Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
