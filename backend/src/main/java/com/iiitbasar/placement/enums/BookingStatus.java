package com.iiitbasar.placement.enums;

import java.util.Set;

/** The only place that defines how a booking request may move between statuses. */
public enum BookingStatus {
    PENDING,
    APPROVED,
    REJECTED,
    CANCELLED;

    /** APPROVED becomes CANCELLED only when the TPO cancels the confirmed drive. */
    public boolean canMoveTo(BookingStatus next) {

        Set<BookingStatus> allowed = switch (this) {
            case PENDING -> Set.of(APPROVED, REJECTED, CANCELLED);
            case APPROVED -> Set.of(CANCELLED);
            case REJECTED, CANCELLED -> Set.of();
        };

        return allowed.contains(next);
    }
}
