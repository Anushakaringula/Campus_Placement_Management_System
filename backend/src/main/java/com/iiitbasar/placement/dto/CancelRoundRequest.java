package com.iiitbasar.placement.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** `replace` may be missing or true for a mandatory round, which always gets a replacement. */
public record CancelRoundRequest(

    @NotBlank(message = "Enter a reason. The candidates will read it")
    @Size(max = 500, message = "The reason must be 500 characters or fewer")
    String reason,

    Boolean replace

) {
}
