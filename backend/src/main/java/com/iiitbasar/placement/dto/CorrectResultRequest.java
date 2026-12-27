package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.enums.RoundResultStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** `version` is the one that the page loaded. */
public record CorrectResultRequest(

    @NotNull(message = "Choose the correct result")
    RoundResultStatus status,

    @NotBlank(message = "Enter a reason")
    @Size(max = 500, message = "The reason must be 500 characters or fewer")
    String reason,

    @NotNull(message = "The version is missing")
    Integer version

) {
}
