package com.iiitbasar.placement.dto;

/** Slots that have not started, except `pending`: every request waiting for a review. */
public record SlotCounts(
    long available,
    long pending,
    long booked,
    long blocked
) {
}
