package com.iiitbasar.placement;

import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Two kinds of test. whileHolding() keeps one transaction open on purpose, so the
 * second request always meets the lock. race() releases many requests at once.
 */
abstract class ConcurrencyTestSupport extends ApiTestSupport {

    @Autowired
    private PlatformTransactionManager transactionManager;

    final ExecutorService threads = Executors.newFixedThreadPool(8);

    @AfterEach
    void stopThreads() {
        threads.shutdownNow();
    }

    /** Runs `first` without committing, checks that `second` is blocked by it, then commits. */
    Reply whileHolding(Runnable first, Supplier<Reply> second) {
        List<Future<Reply>> started = new ArrayList<>();

        inTransaction(() -> {
            first.run();
            Future<Reply> waiting = threads.submit(second::get);
            started.add(waiting);
            assertThatThrownBy(() -> waiting.get(700, TimeUnit.MILLISECONDS))
                .as("the second request must wait for the lock")
                .isInstanceOf(TimeoutException.class);
        });

        return get(started.getFirst());
    }

    void inTransaction(Runnable work) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> work.run());
    }

    interface Request {
        Supplier<Integer> number(int i);
    }

    /** Releases all requests at the same moment and returns their HTTP statuses in order. */
    List<Integer> race(int count, Request request) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Supplier<Integer> task = request.number(i);
            futures.add(threads.submit(() -> {
                start.await();
                return task.get();
            }));
        }
        start.countDown();
        return futures.stream().map(this::get).toList();
    }

    <T> T get(Future<T> future) {
        try {
            return future.get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    long userId(String email) {
        return jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
    }
}
