package com.iiitbasar.placement.dto;

/** How many rows were saved, and how many of the file were left out. */
public record ImportResult(
    int imported,
    int skipped
) {
}
