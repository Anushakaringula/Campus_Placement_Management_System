package com.iiitbasar.placement.enums;

/** What an import would do with one row of the file. */
public enum ImportRowStatus {
    /** Will be saved. */
    VALID,
    /** Already the same in the database, or left empty. */
    UNCHANGED,
    /** The same key is in the file twice, or already in the database. */
    DUPLICATE,
    INVALID
}
