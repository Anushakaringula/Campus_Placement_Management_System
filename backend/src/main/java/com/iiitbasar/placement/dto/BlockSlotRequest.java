package com.iiitbasar.placement.dto;

import jakarta.validation.constraints.*;

public record BlockSlotRequest(

    @NotBlank(message = "Reason is required")
    @Size(max = 255, message = "Reason must be 255 characters or fewer")
    String reason

) {
}
