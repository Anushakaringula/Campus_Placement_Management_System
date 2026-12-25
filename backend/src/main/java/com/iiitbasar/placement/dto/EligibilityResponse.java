package com.iiitbasar.placement.dto;

import java.util.List;

/** `reasons` is empty when the student is eligible. `placed` means that a company has already selected the student. */
public record EligibilityResponse(
    boolean eligible,
    boolean profileComplete,
    boolean profileVerified,
    boolean placed,
    List<String> reasons
) {
}
