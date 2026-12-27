package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.enums.EligibilityRule;

/** One rule of a job compared with the student. `actual` is null when the student has not provided the value. */
public record EligibilityCriterion(
    EligibilityRule rule,
    String label,
    String required,
    String actual,
    boolean passed
) {
}
