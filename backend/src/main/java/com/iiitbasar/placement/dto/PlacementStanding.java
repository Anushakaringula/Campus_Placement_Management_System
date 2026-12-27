package com.iiitbasar.placement.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.math.BigDecimal;

/**
 * How far a student has come: selections by companies, and the present state of all their offers.
 * These are facts. Whether they mean "placed" is decided by the policy.
 */
public record PlacementStanding(
    @JsonIgnore Long userId,
    long selections,
    long pending,
    long accepted,
    long declined,
    long expired,
    long revoked,
    /** The best accepted package. Null without an accepted offer. */
    BigDecimal bestAccepted
) {

    /** For a student whom nobody has selected. Only selected students get offers. */
    public static final PlacementStanding NONE = new PlacementStanding(null, 0, 0, 0, 0, 0, 0, null);
}
