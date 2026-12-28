package com.iiitbasar.placement.service;

import com.iiitbasar.placement.controller.HealthController;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DatabaseCheckTest {

    private final DataSource dataSource = mock(DataSource.class);
    private final HealthController controller = new HealthController(new DatabaseCheck(dataSource));

    @Test
    void manyQuestionsAtOnceAskTheDatabaseOnceAndGiveTheConnectionBack() throws Exception {
        Connection connection = mock(Connection.class);
        when(connection.isValid(anyInt())).thenReturn(true);
        when(dataSource.getConnection()).thenReturn(connection);

        assertThat(IntStream.range(0, 50).parallel()
            .mapToObj(i -> controller.ready().getStatusCode().value()).distinct()).containsExactly(200);

        verify(dataSource, times(1)).getConnection();
        verify(connection).close();
    }

    @Test
    void withoutADatabaseTheApplicationIsNotReadyButStillAlive() throws Exception {
        when(dataSource.getConnection()).thenThrow(new SQLException("refused by secret-host"));

        assertThat(controller.ready().getStatusCode().value()).isEqualTo(503);
        assertThat(controller.ready().getBody()).hasToString("{status=DOWN}");
        assertThat(controller.health()).containsEntry("status", "UP");
    }

    @Test
    void aDatabaseThatDoesNotAnswerIsNotWaitedForLong() throws Exception {
        CountDownLatch interrupted = new CountDownLatch(1);
        when(dataSource.getConnection()).thenAnswer(call -> {
            try {
                Thread.sleep(Duration.ofSeconds(30));
            } catch (InterruptedException e) {
                interrupted.countDown();
            }
            throw new SQLException("too late");
        });

        long start = System.nanoTime();
        assertThat(controller.ready().getStatusCode().value()).isEqualTo(503);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(5));
        assertThat(interrupted.await(2, java.util.concurrent.TimeUnit.SECONDS)).as("the waiting thread ends").isTrue();
    }
}
