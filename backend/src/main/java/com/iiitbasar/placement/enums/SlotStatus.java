package com.iiitbasar.placement.enums;

import java.util.Set;

/** The only place that defines how a drive slot may move between statuses. */
public enum SlotStatus {
    AVAILABLE,
    RESERVED,
    BOOKED,
    BLOCKED;

    /** AVAILABLE goes straight to BOOKED when the TPO places a drive without a booking request. */
    public boolean canMoveTo(SlotStatus next) {

        Set<SlotStatus> allowed = switch (this) {
            case AVAILABLE -> Set.of(RESERVED, BOOKED, BLOCKED);
            case RESERVED -> Set.of(BOOKED, AVAILABLE);
            case BOOKED, BLOCKED -> Set.of(AVAILABLE);
        };

        return allowed.contains(next);
    }
}
