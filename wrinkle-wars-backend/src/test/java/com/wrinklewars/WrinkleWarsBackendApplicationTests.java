package com.wrinklewars;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Checks application context startup and database connectivity using the configured test data source. */
@SpringBootTest
@ActiveProfiles("test")
class WrinkleWarsBackendApplicationTests {

    @Autowired
    private DataSource dataSource;

    @Test
    void contextLoads() {
    }

    @Test
    void databaseConnectionIsValid() throws SQLException {
        try (var connection = dataSource.getConnection()) {
            assertTrue(connection.isValid(5));
        }
    }
}
