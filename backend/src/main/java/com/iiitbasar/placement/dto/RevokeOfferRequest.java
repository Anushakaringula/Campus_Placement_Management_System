package com.iiitbasar.placement.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RevokeOfferRequest(

    @NotBlank(message = "Enter a reason. The student will read it")
    @Size(max = 500, message = "The reason must be 500 characters or fewer")
    String reason

) {
}
