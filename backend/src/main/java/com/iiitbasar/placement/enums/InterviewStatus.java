package com.iiitbasar.placement.enums;

/**
 * SCHEDULED -> COMPLETED or CANCELLED. Both are final.
 * There is no pass or fail here: the result is the application's status.
 */
public enum InterviewStatus {
    SCHEDULED,
    COMPLETED,
    CANCELLED;

    public boolean canMoveTo(InterviewStatus next) {
        return this == SCHEDULED && next != SCHEDULED;
    }
}
