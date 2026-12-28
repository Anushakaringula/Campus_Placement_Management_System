package com.iiitbasar.placement.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Whether the database answers. Everybody may ask, so the answer is kept for a while: however many ask, the
 * database gets one small question per period, and at most one of its few connections is used.
 */
@Component
public class DatabaseCheck {

    private static final Logger log = LoggerFactory.getLogger(DatabaseCheck.class);

    static final Duration KEEP = Duration.ofSeconds(30);
    static final Duration LIMIT = Duration.ofSeconds(3);

    private final DataSource dataSource;

    private boolean up;
    private long checkedAt;
    private boolean checked;

    public DatabaseCheck(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /** synchronized: those who ask during a check wait for its answer instead of starting their own. */
    public synchronized boolean isUp() {

        if (!checked || System.nanoTime() - checkedAt > KEEP.toNanos()) {
            up = ask();
            checkedAt = System.nanoTime();
            checked = true;
        }

        return up;
    }

    /** In its own thread, because waiting for a free connection alone may take 30 seconds. */
    private boolean ask() {

        FutureTask<Boolean> question = new FutureTask<>(() -> {
            try (Connection connection = dataSource.getConnection()) {
                return connection.isValid((int) LIMIT.toSeconds());
            }
        });
        Thread.ofVirtual().name("database-check").start(question);

        try {
            return question.get(LIMIT.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            log.warn("The database did not answer within {} seconds", LIMIT.toSeconds());
        } catch (ExecutionException e) {
            log.warn("The database cannot be reached: {}", e.getCause().getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            question.cancel(true);
        }
        return false;
    }
}
