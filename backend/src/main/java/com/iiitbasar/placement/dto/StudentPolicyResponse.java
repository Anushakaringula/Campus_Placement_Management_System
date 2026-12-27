package com.iiitbasar.placement.dto;

/**
 * The policy, and what it means for one student right now. `acceptanceProblem` says why no further
 * offer can be accepted, and is null if one can.
 */
public record StudentPolicyResponse(
    PolicyResponse policy,
    PlacementStanding standing,
    boolean placed,
    String acceptanceProblem
) {
}
