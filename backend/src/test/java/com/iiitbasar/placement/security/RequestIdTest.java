package com.iiitbasar.placement.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import com.iiitbasar.placement.config.PasswordResetConfig;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequestIdTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    @AfterEach
    void clear() {
        MDC.clear();
    }

    @Test
    void aRequestHasOneIdAndTheThreadIsCleanAfterwards() throws Exception {
        AtomicReference<String> during = new AtomicReference<>();
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(new MockHttpServletRequest(), response, (req, res) -> during.set(RequestId.current()));

        assertThat(during.get()).isNotBlank().isEqualTo(response.getHeader(RequestId.HEADER));
        assertThat(RequestId.current()).isNull();
    }

    @Test
    void theThreadIsCleanAfterAFailureToo() {
        assertThatThrownBy(() -> filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(),
            (req, res) -> {
                throw new IllegalStateException("broken");
            })).hasMessage("broken");

        assertThat(RequestId.current()).isNull();
    }

    @Test
    void onlyASafeIdIsAcceptedFromOutside() {
        assertThat(RequestId.acceptOrCreate("abc-12345")).isEqualTo("abc-12345");

        for (String unsafe : List.of("", "short", "a".repeat(65), "abcdefgh\nERROR fake line", "abcdefgh ijk", "<b>abcdefgh")) {
            assertThat(RequestId.acceptOrCreate(unsafe)).as(unsafe).isNotEqualTo(unsafe).hasSize(36);
        }
        assertThat(RequestId.acceptOrCreate(null)).hasSize(36);
    }

    /** One thread, so the second task runs where the first one ran, also after the first one failed. */
    @Test
    void aBackgroundThreadKeepsTheIdOnlyForItsTask() throws Exception {
        ThreadPoolTaskExecutor executor = new PasswordResetConfig().passwordResetExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.initialize();
        try {
            AtomicReference<String> seen = new AtomicReference<>();

            MDC.put(RequestId.KEY, "request-1");
            executor.submit(() -> seen.set(RequestId.current())).get(5, TimeUnit.SECONDS);
            assertThat(seen.get()).isEqualTo("request-1");
            var failing = executor.submit(() -> {
                throw new IllegalStateException("broken");
            });
            assertThatThrownBy(() -> failing.get(5, TimeUnit.SECONDS)).hasRootCauseMessage("broken");

            MDC.clear();
            executor.submit(() -> seen.set(RequestId.current())).get(5, TimeUnit.SECONDS);
            assertThat(seen.get()).as("a task without a request").isNull();

            executor.getThreadPoolExecutor().submit(() -> seen.set(RequestId.current())).get(5, TimeUnit.SECONDS);
            assertThat(seen.get()).as("the thread itself").isNull();
        } finally {
            executor.shutdown();
        }
    }
}
