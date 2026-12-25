package com.iiitbasar.placement.dto;

/** `upcoming` is scheduled for today or later, as in StudentInterviewResponse. */
public record InterviewCounts(
    long upcoming,
    long completed
) {
}
