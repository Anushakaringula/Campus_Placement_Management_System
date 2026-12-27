package com.iiitbasar.placement.dto;

/**
 * For the TPO. Selected means that a company chose the student. Only an accepted offer means that the
 * student has agreed too. Every student with an accepted offer is also a selected one.
 */
public record OfferSummary(
    OfferCounts offers,
    long selectedStudents
) {
}
