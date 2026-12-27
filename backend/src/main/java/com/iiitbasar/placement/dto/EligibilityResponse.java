package com.iiitbasar.placement.dto;

import java.util.List;

/**
 * `reasons` is empty when the student is eligible. `placed` means that the student counts as placed under the present
 * policy. `policyRestricted` means that the placement policy itself refuses this job, whatever its own rules are.
 * `criteria` lists every rule that applies to this job, passed or not. Rules that the company did not set are left out.
 */
public record EligibilityResponse(
    boolean eligible,
    boolean profileComplete,
    boolean profileVerified,
    boolean placed,
    boolean policyRestricted,
    List<String> reasons,
    List<EligibilityCriterion> criteria
) {
}
