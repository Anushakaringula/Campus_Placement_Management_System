package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.enums.InterviewMode;
import com.iiitbasar.placement.enums.RoundType;
import jakarta.validation.constraints.*;

import java.time.LocalDateTime;

/**
 * Used to add and edit a round. Status, order and job are not accepted here: they have their own
 * endpoints or come from the URL. The schedule may stay empty while the process is being planned.
 */
public record RoundRequest(

    @NotNull(message = "Choose a round type")
    RoundType type,

    @NotBlank(message = "Round name is required")
    @Size(max = 100, message = "Round name must be 100 characters or fewer")
    String name,

    @NotNull(message = "Choose whether the round is mandatory")
    Boolean mandatory,

    @Size(max = 2000, message = "Instructions must be 2,000 characters or fewer")
    String instructions,

    /** Local date and time in India, without an offset, such as 2027-01-15T10:30. */
    LocalDateTime scheduledAt,

    InterviewMode mode,

    @Size(max = 255, message = "Venue must be 255 characters or fewer")
    String venue,

    @Size(max = 500, message = "Meeting link must be 500 characters or fewer")
    @Pattern(
        regexp = "^\\s*(https?://[^\\s/?#]+\\S*)?\\s*$",
        message = "Meeting link must start with http:// or https://"
    )
    String meetingLink

) {
}
