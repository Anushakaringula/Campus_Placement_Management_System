package com.iiitbasar.placement.enums;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static com.iiitbasar.placement.enums.DriveStatus.*;
import static org.assertj.core.api.Assertions.assertThat;

class DriveStatusTest {

    @Test
    void onlyTheAllowedTransitionsArePossible() {
        Map<DriveStatus, Set<DriveStatus>> allowed = Map.of(
            SCHEDULED, Set.of(ONGOING, CANCELLED),
            ONGOING, Set.of(COMPLETED, CANCELLED),
            COMPLETED, Set.of(),
            CANCELLED, Set.of());

        for (DriveStatus from : values()) {
            for (DriveStatus to : values()) {
                assertThat(from.canMoveTo(to)).as(from + " -> " + to).isEqualTo(allowed.get(from).contains(to));
            }
        }
    }
}
