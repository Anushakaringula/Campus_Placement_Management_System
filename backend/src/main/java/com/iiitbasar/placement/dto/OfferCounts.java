package com.iiitbasar.placement.dto;

/**
 * `total` and the five after it count offers. `studentsWithAcceptedOffer` counts people: a student
 * who accepted two offers is one student.
 */
public record OfferCounts(
    long total,
    long pending,
    long accepted,
    long declined,
    long expired,
    long revoked,
    long studentsWithAcceptedOffer
) {
}
