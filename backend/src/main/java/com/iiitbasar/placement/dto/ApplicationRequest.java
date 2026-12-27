package com.iiitbasar.placement.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The job comes from the URL and the student from the token. A resume is optional: an uploaded one or a link.
 * The resume link is stored as text only: the server never opens it.
 */
public record ApplicationRequest(

    /** One of the student's uploaded resumes. */
    Long resumeId,

    @Size(max = 255, message = "Resume link must be 255 characters or fewer")
    @Pattern(
        regexp = "^https?://[^\\s/?#]+\\S*$",
        message = "Resume link must start with http:// or https://"
    )
    String resumeUrl

) {
}
