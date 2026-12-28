package com.iiitbasar.placement.dto;

/** How many places of a job are taken by offers that are waiting or accepted. */
public record JobPlaces(
    Long jobId,
    long used
) {
}
