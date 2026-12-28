package com.iiitbasar.placement.exception;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

/** Tells database constraint errors apart, so each one gets the right response. */
public final class DatabaseErrors {

    /** PostgreSQL error code for unique_violation. */
    private static final String UNIQUE_VIOLATION = "23505";

    /** PostgreSQL error code for exclusion_violation, used by the overlap constraints. */
    private static final String EXCLUSION_VIOLATION = "23P01";

    /** PostgreSQL error code for foreign_key_violation. */
    private static final String FOREIGN_KEY_VIOLATION = "23503";

    /** PostgreSQL error code for check_violation. */
    private static final String CHECK_VIOLATION = "23514";

    /** Every CHECK of the migrations starts like this. */
    private static final String CHECK_PREFIX = "chk_";

    private DatabaseErrors() {
    }

    public static boolean isUniqueViolation(DataIntegrityViolationException ex) {
        return hasState(ex, UNIQUE_VIOLATION);
    }

    public static boolean isOverlap(DataIntegrityViolationException ex) {
        return hasState(ex, EXCLUSION_VIOLATION);
    }

    /** Another record that is needed is gone, or this one is still in use. */
    public static boolean isBrokenReference(DataIntegrityViolationException ex) {
        return hasState(ex, FOREIGN_KEY_VIOLATION);
    }

    /** One of the CHECK rules of the migrations refused a value. */
    public static boolean isRefusedValue(DataIntegrityViolationException ex) {
        return hasState(ex, CHECK_VIOLATION)
                && ((ConstraintViolationException) ex.getCause()).getConstraintName() instanceof String name
                && name.startsWith(CHECK_PREFIX);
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
