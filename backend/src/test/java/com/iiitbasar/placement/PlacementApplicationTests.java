package com.iiitbasar.placement;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Integration tests for Step 0.
 *
 * @SpringBootTest starts the FULL application context (same as running the app,
 * minus the web server port), using the real application.properties. So these tests
 * need the real PostgreSQL database to be reachable.
 */
@SpringBootTest
class PlacementApplicationTests {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /** Passes if every bean (DataSource, Hibernate, MVC, ...) was created without errors. */
    @Test
    void contextLoads() {
    }

    /** Proves we obtained a live JDBC connection to PostgreSQL. */
    @Test
    void dataSourceProvidesValidPostgresConnection() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            assertThat(connection.isValid(2)).isTrue();
            assertThat(connection.getMetaData().getDatabaseProductName()).isEqualTo("PostgreSQL");
        }
    }

    /** Proves we are connected to the right database as the right user. */
    @Test
    void connectedToCampusPlacementDatabaseAsPlacementUser() {
        String database = jdbcTemplate.queryForObject("SELECT current_database()", String.class);
        String user = jdbcTemplate.queryForObject("SELECT current_user", String.class);

        assertThat(database).isEqualTo("campus_placement");
        assertThat(user).isEqualTo("placement_user");
    }
}
