package com.iiitbasar.placement.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The reason is for the company and the TPO. Students never see it. */
public record RejectApplicationRequest(

    @NotBlank(message = "Reason is required")
    @Size(max = 500, message = "Reason must be 500 characters or fewer")
    String reason

) {
}
