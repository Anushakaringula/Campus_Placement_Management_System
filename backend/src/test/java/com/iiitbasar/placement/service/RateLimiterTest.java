package com.iiitbasar.placement.service;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.InstantSource;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimiterTest {

    private Instant now = Instant.parse("2027-01-01T10:00:00Z");
    private final InstantSource source = () -> now;
    private final Clock clock = source.withZone(ZoneOffset.UTC);
    private final RateLimiter limiter = new RateLimiter(clock, 15);

    @Test
    void refusesRequestsOverTheLimitUntilTheWindowEnds() {
        assertThat(limiter.allow("a", 2)).isTrue();
        assertThat(limiter.allow("a", 2)).isTrue();
        assertThat(limiter.allow("a", 2)).isFalse();

        now = now.plusSeconds(15 * 60 - 1);
        assertThat(limiter.allow("a", 2)).isFalse();

        now = now.plusSeconds(1);
        assertThat(limiter.allow("a", 2)).isTrue();
    }

    @Test
    void countsEachKeySeparately() {
        assertThat(limiter.allow("a", 1)).isTrue();
        assertThat(limiter.allow("a", 1)).isFalse();
        assertThat(limiter.allow("b", 1)).isTrue();
    }
}
