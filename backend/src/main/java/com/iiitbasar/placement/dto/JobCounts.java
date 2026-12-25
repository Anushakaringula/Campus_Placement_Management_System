package com.iiitbasar.placement.dto;

/** `open` is published and within the deadline; `expired` is published but past it. */
public record JobCounts(
    long total,
    long draft,
    long open,
    long expired,
    long closed
) {
}
