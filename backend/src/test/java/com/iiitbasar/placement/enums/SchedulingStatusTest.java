package com.iiitbasar.placement.enums;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class SchedulingStatusTest {

    @Test
    void slotsFollowTheAllowedTransitions() {
        Map<SlotStatus, Set<SlotStatus>> allowed = Map.of(
            SlotStatus.AVAILABLE, Set.of(SlotStatus.RESERVED, SlotStatus.BOOKED, SlotStatus.BLOCKED),
            SlotStatus.RESERVED, Set.of(SlotStatus.BOOKED, SlotStatus.AVAILABLE),
            SlotStatus.BOOKED, Set.of(SlotStatus.AVAILABLE),
            SlotStatus.BLOCKED, Set.of(SlotStatus.AVAILABLE));

        for (SlotStatus from : SlotStatus.values()) {
            for (SlotStatus to : SlotStatus.values()) {
                assertThat(from.canMoveTo(to)).as(from + " -> " + to).isEqualTo(allowed.get(from).contains(to));
            }
        }
    }

    @Test
    void bookingRequestsFollowTheAllowedTransitions() {
        Map<BookingStatus, Set<BookingStatus>> allowed = Map.of(
            BookingStatus.PENDING, Set.of(BookingStatus.APPROVED, BookingStatus.REJECTED, BookingStatus.CANCELLED),
            BookingStatus.APPROVED, Set.of(BookingStatus.CANCELLED),
            BookingStatus.REJECTED, Set.of(),
            BookingStatus.CANCELLED, Set.of());

        for (BookingStatus from : BookingStatus.values()) {
            for (BookingStatus to : BookingStatus.values()) {
                assertThat(from.canMoveTo(to)).as(from + " -> " + to).isEqualTo(allowed.get(from).contains(to));
            }
        }
    }
}
