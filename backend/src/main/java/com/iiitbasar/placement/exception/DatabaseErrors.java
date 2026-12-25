package com.iiitbasar.placement.exception;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

/** Tells database constraint errors apart, so each one gets the right response. */
public final class DatabaseErrors {

    /** PostgreSQL error code for unique_violation. */
    private static final String UNIQUE_VIOLATION = "23505";

    /** PostgreSQL error code for exclusion_violation, used by the overlap constraints. */
    private static final String EXCLUSION_VIOLATION = "23P01";

    private DatabaseErrors() {
    }

    public static boolean isUniqueViolation(DataIntegrityViolationException ex) {
        return hasState(ex, UNIQUE_VIOLATION);
    }

    public static boolean isOverlap(DataIntegrityViolationException ex) {
        return hasState(ex, EXCLUSION_VIOLATION);
    }

    private static boolean hasState(DataIntegrityViolationException ex, String state) {
        return ex.getCause() instanceof ConstraintViolationException cause
                && state.equals(cause.getSQLState());
    }

    public static boolean violates(DataIntegrityViolationException ex, String constraintName) {
        return isUniqueViolation(ex)
                && constraintName.equalsIgnoreCase(
                    ((ConstraintViolationException) ex.getCause()).getConstraintName());
    }
}
