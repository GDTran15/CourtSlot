package com.courtslot.courtslot_backend.facility;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class FacilityUniquenessMigrationTest {
    @Test
    void migrationPreventsDuplicatePairsButAllowsDifferentNamesOrAddresses() throws Exception {
        try (Connection connection = database(); var statement = connection.createStatement()) {
            statement.execute("create table facilities (name varchar(255), address varchar(255))");
            statement.execute(migration());
            statement.execute("insert into facilities values ('Court', 'First address')");
            SQLException duplicate = assertThrows(SQLException.class,
                    () -> statement.execute("insert into facilities values ('Court', 'First address')"));
            assertEquals("23505", duplicate.getSQLState());
            statement.execute("insert into facilities values ('Court', 'Second address')");
            statement.execute("insert into facilities values ('Other court', 'First address')");
        }
    }

    @Test
    void migrationFailsWithoutRemovingExistingDuplicates() throws Exception {
        try (Connection connection = database(); var statement = connection.createStatement()) {
            statement.execute("create table facilities (name varchar(255), address varchar(255))");
            statement.execute("insert into facilities values ('Court', 'Address'), ('Court', 'Address')");
            String sql = migration();
            assertThrows(SQLException.class, () -> statement.execute(sql));
            try (var rows = statement.executeQuery("select count(*) from facilities")) {
                assertTrue(rows.next());
                assertEquals(2, rows.getInt(1));
            }
        }
    }

    private Connection database() throws SQLException {
        return DriverManager.getConnection("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL", "sa", "");
    }

    private String migration() throws Exception {
        try (var stream = getClass().getResourceAsStream(
                "/db/migration/V7__add_facility_name_address_unique_constraint.sql")) {
            assertNotNull(stream, "The facility uniqueness migration must be present");
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
