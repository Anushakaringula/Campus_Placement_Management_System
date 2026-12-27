package com.iiitbasar.placement.enums;

/**
 * Attendance and result of one candidate in one round, in one value, so that "absent but passed"
 * cannot exist. Until the round is published the company may change it in any direction. Afterwards
 * only RoundCorrectionService changes it, after checking what depends on it.
 */
public enum RoundResultStatus {
    /** Nothing recorded yet. */
    PENDING,
    /** Took part, and the result is not decided yet. */
    PRESENT,
    PASSED,
    FAILED,
    ABSENT;

    /** Every candidate still in the process needs a decision before the round can be published. */
    public boolean isDecided() {
        return this == PASSED || this == FAILED || this == ABSENT;
    }
}
