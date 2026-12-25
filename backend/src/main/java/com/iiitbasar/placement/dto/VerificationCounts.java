package com.iiitbasar.placement.dto;

public record VerificationCounts(
    long pending,
    long verified,
    long rejected
) {
}
