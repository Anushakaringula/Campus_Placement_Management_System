package com.iiitbasar.placement.config;

import com.iiitbasar.placement.service.NotificationEmailSender;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Looks for due emails again and again in one background thread. fixedDelay counts from the end
 * of the last run, so runs never overlap. Tests switch the whole class off.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty("app.notifications.email.enabled")
public class NotificationEmailWorker {

    private final NotificationEmailSender sender;

    public NotificationEmailWorker(NotificationEmailSender sender) {
        this.sender = sender;
    }

    @Scheduled(
        initialDelayString = "${app.notifications.email.poll-delay-ms}",
        fixedDelayString = "${app.notifications.email.poll-delay-ms}"
    )
    public void sendDue() {
        sender.sendDue();
    }
}
