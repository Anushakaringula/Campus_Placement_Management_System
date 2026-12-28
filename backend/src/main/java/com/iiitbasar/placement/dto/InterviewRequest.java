package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.enums.InterviewMode;
import jakarta.validation.constraints.*;

import java.time.LocalDateTime;

/**
 * Used to schedule and reschedule. There is deliberately no status, feedback or
 * application field: they have their own endpoints or come from the URL.
 * InterviewService checks the time and what each mode needs.
 */
public record InterviewRequest(

    @NotBlank(message = "Round name is required")
    @Size(max = 100, message = "Round name must be 100 characters or fewer")
    String roundName,

    /** Local date and time in India, without an offset, such as 2027-01-15T10:30. */
    @NotNull(message = "Interview date and time are required")
    LocalDateTime scheduledAt,

    /** Left out: 60 for a new interview, and no change for an existing one. */
    @Min(value = 15, message = "The duration must be between 15 and 480 minutes")
    @Max(value = 480, message = "The duration must be between 15 and 480 minutes")
    Integer durationMinutes,

    @NotNull(message = "Interview mode is required")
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
