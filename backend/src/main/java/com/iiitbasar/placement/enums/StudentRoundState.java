package com.iiitbasar.placement.enums;

/**
 * A round as the student may see it. Built from published facts and the clock only, so it never
 * reveals attendance or a result that the company saved but did not publish.
 */
public enum StudentRoundState {
    /** Still to come. */
    UPCOMING,
    /** The student is invited, and the time has not been reached. */
    SCHEDULED,
    /** The time has been reached. The results are not published. */
    AWAITING_RESULT,
    PASSED,
    FAILED,
    ABSENT,
    /** The student's application ended before this round, or the student joined after it. */
    NOT_TAKEN,
    /** An optional round that the company left out. */
    NOT_HELD,
    /** The company cancelled it after inviting the candidates. */
    CANCELLED
}
