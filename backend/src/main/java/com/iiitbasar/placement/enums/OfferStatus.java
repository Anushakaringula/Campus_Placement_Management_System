package com.iiitbasar.placement.enums;

import java.util.Set;

/**
 * RELEASED -> ACCEPTED, DECLINED, EXPIRED or REVOKED. All four are final.
 * This is the only place that defines the moves of an offer.
 */
public enum OfferStatus {
    /** Waiting for the student's answer. */
    RELEASED,
    ACCEPTED,
    DECLINED,
    /** The student did not answer before the deadline. */
    EXPIRED,
    /** The company took it back before the student answered. */
    REVOKED;

    public boolean canMoveTo(OfferStatus next) {

        Set<OfferStatus> allowed = switch (this) {
            case RELEASED -> Set.of(ACCEPTED, DECLINED, EXPIRED, REVOKED);
            case ACCEPTED, DECLINED, EXPIRED, REVOKED -> Set.of();
        };

        return allowed.contains(next);
    }

    /** An application has at most one such offer. The database guarantees it too. */
    public boolean isActive() {
        return this == RELEASED || this == ACCEPTED;
    }
}
