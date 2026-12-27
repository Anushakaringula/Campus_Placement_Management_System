package com.iiitbasar.placement.enums;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class RoundStatusTest {

    @Test
    void onlyTheseMovesAreAllowed() {
        Map<RoundStatus, Set<RoundStatus>> allowed = Map.of(
            RoundStatus.PLANNED, Set.of(RoundStatus.OPEN, RoundStatus.SKIPPED),
            RoundStatus.OPEN, Set.of(RoundStatus.PUBLISHED, RoundStatus.CANCELLED));

        for (RoundStatus from : RoundStatus.values()) {
            for (RoundStatus to : RoundStatus.values()) {
                assertThat(from.canMoveTo(to)).as(from + " to " + to)
                    .isEqualTo(allowed.getOrDefault(from, Set.of()).contains(to));
            }
        }
    }
}
