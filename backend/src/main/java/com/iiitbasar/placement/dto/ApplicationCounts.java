package com.iiitbasar.placement.dto;

/** `pending` means APPLIED: the company has not acted yet. `total` includes withdrawn ones. */
public record ApplicationCounts(
    long total,
    long pending,
    long shortlisted,
    long selected,
    long rejected,
    long withdrawn
) {
}
