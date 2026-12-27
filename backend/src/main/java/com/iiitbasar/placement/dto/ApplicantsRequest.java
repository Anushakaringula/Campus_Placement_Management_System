package com.iiitbasar.placement.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Set;

/** Several applicants of one job, to shortlist or to select. Either all of them are changed, or none. */
public record ApplicantsRequest(

    @NotEmpty(message = "Choose at least one applicant")
    @Size(max = 1000, message = "Choose at most 1,000 applicants at once")
    Set<@NotNull(message = "An applicant is missing") Long> applicationIds

) {
}
