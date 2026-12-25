package com.iiitbasar.placement.enums;

import java.util.Set;

/** The only place that defines how an application may move between statuses. */
public enum ApplicationStatus {
    APPLIED,
    SHORTLISTED,
    SELECTED,
    REJECTED,
    WITHDRAWN;

    public boolean isFinal() {
        return this == SELECTED || this == REJECTED || this == WITHDRAWN;
    }

    /** SELECTED, REJECTED and WITHDRAWN are final, so nothing follows them. */
    public boolean canMoveTo(ApplicationStatus next) {

        Set<ApplicationStatus> allowed = switch (this) {
            case APPLIED -> Set.of(SHORTLISTED, REJECTED, WITHDRAWN);
            case SHORTLISTED -> Set.of(SELECTED, REJECTED, WITHDRAWN);
            case SELECTED, REJECTED, WITHDRAWN -> Set.of();
        };

        return allowed.contains(next);
    }
}
