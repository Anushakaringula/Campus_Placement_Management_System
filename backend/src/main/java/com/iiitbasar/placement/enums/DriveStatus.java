package com.iiitbasar.placement.enums;

import java.util.Set;

/** The only place that defines how a placement drive may move between statuses. */
public enum DriveStatus {
    SCHEDULED,
    ONGOING,
    COMPLETED,
    CANCELLED;

    /** COMPLETED and CANCELLED are final, so nothing follows them. */
    public boolean canMoveTo(DriveStatus next) {

        Set<DriveStatus> allowed = switch (this) {
            case SCHEDULED -> Set.of(ONGOING, CANCELLED);
            case ONGOING -> Set.of(COMPLETED, CANCELLED);
            case COMPLETED, CANCELLED -> Set.of();
        };

        return allowed.contains(next);
    }

    public boolean hasEnded() {
        return this == COMPLETED || this == CANCELLED;
    }
}
