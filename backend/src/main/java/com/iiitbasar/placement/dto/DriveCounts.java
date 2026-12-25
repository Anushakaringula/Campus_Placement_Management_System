package com.iiitbasar.placement.dto;

public record DriveCounts(
    long total,
    long scheduled,
    long ongoing,
    long completed,
    long cancelled
) {
}
