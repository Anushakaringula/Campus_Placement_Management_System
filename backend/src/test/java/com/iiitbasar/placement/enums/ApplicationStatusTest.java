package com.iiitbasar.placement.enums;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static com.iiitbasar.placement.enums.ApplicationStatus.*;
import static org.assertj.core.api.Assertions.assertThat;

class ApplicationStatusTest {

    /** Checks all 25 combinations, so a new rule cannot be added by accident. */
    @Test
    void onlyTheDocumentedMovesAreAllowed() {
        Map<ApplicationStatus, Set<ApplicationStatus>> allowed = Map.of(
            APPLIED, Set.of(SHORTLISTED, REJECTED, WITHDRAWN),
            SHORTLISTED, Set.of(SELECTED, REJECTED, WITHDRAWN));

        for (ApplicationStatus from : values()) {
            for (ApplicationStatus to : values()) {
                assertThat(from.canMoveTo(to)).as(from + " to " + to)
                    .isEqualTo(allowed.getOrDefault(from, Set.of()).contains(to));
            }
        }
    }
}
