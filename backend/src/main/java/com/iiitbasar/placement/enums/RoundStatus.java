package com.iiitbasar.placement.enums;

import java.util.Set;

/**
 * PLANNED -> OPEN -> PUBLISHED. An optional round that the company passes over becomes SKIPPED.
 * An OPEN round can be CANCELLED. If it is mandatory, a new round always takes its place.
 * Results can be recorded only while a round is OPEN. Once it is PUBLISHED, one result at a time
 * can be corrected, with a reason.
 */
public enum RoundStatus {
    PLANNED,
    OPEN,
    PUBLISHED,
    SKIPPED,
    CANCELLED;

    public boolean canMoveTo(RoundStatus next) {

        Set<RoundStatus> allowed = switch (this) {
            case PLANNED -> Set.of(OPEN, SKIPPED);
            case OPEN -> Set.of(PUBLISHED, CANCELLED);
            case PUBLISHED, SKIPPED, CANCELLED -> Set.of();
        };

        return allowed.contains(next);
    }

    /** Nothing about the round itself can change any more. */
    public boolean isFinished() {
        return this == PUBLISHED || this == SKIPPED || this == CANCELLED;
    }
}
