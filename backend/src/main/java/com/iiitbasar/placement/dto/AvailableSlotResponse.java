package com.iiitbasar.placement.dto;

import java.time.LocalDateTime;

/** All that a company may know about a slot. The TPO's notes are left out. */
public record AvailableSlotResponse(
    Long id,
    LocalDateTime startAt,
    LocalDateTime endAt
) {
}
