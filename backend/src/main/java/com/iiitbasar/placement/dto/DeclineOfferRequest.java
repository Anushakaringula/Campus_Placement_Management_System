package com.iiitbasar.placement.dto;

import jakarta.validation.constraints.Size;

/** The reason is optional. */
public record DeclineOfferRequest(

    @Size(max = 500, message = "The reason must be 500 characters or fewer")
    String reason

) {
}
