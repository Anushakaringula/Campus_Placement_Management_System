package com.iiitbasar.placement.dto;

import jakarta.validation.constraints.Size;

/** Optional internal notes. Students and the TPO never see them. */
public record CompleteInterviewRequest(

    @Size(max = 5000, message = "Feedback must be 5,000 characters or fewer")
    String feedback

) {
}
