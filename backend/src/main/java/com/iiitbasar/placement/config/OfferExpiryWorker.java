package com.iiitbasar.placement.config;

import com.iiitbasar.placement.service.OfferService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Closes offers whose deadline has passed. Nothing depends on how soon it runs: every read and every
 * answer compares the deadline with the clock. It makes the end permanent, and tells both sides.
 * If the backend was off at the deadline, the first run afterwards catches up. Tests switch it off.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty("app.offers.expiry.enabled")
public class OfferExpiryWorker {

    private static final int BATCH = 100;

    private final OfferService offerService;

    public OfferExpiryWorker(OfferService offerService) {
        this.offerService = offerService;
    }

    /** Each batch is one transaction, so a long list never holds many locks. */
    @Scheduled(
        initialDelayString = "${app.offers.expiry.delay-ms}",
        fixedDelayString = "${app.offers.expiry.delay-ms}"
    )
    public void expireOverdue() {
        while (offerService.expireOverdue(BATCH) == BATCH) {
            // A full batch means that there may be more.
        }
    }
}
