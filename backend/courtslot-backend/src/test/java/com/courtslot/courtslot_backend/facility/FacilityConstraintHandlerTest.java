package com.courtslot.courtslot_backend.facility;

import com.courtslot.courtslot_backend.exception.GlobalHandlerException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

class FacilityConstraintHandlerTest {
    private final GlobalHandlerException handler = new GlobalHandlerException();

    @Test
    void postgresFacilityUniqueViolationReturns409() {
        var error = violation("uq_facilities_name_address", "23505");
        assertEquals(409, handler.handleDataIntegrityViolation(error).getStatusCode().value());
    }

    @Test
    void unrelatedDatabaseViolationsAreNotReportedAsFacilityDuplicates() {
        for (var error : new DataIntegrityViolationException[]{
                violation("app_users_email_key", "23505"),
                violation("fk_owner_id", "23503"),
                violation(null, "23502")}) {
            assertSame(error, assertThrows(DataIntegrityViolationException.class,
                    () -> handler.handleDataIntegrityViolation(error)));
        }
    }

    private DataIntegrityViolationException violation(String constraint, String state) {
        return new DataIntegrityViolationException("Database constraint failed",
                new ConstraintViolationException("Database constraint failed",
                        new SQLException("Database constraint failed", state), constraint));
    }
}
