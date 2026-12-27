package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.enums.RoundResultStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Results of one candidate or of many. Either all of them are saved, or none. */
public record RoundResultsRequest(

    @NotEmpty(message = "Send at least one result")
    @Size(max = 1000, message = "Save at most 1,000 results at once")
    List<@Valid @NotNull(message = "A result is missing") Item> results

) {

    /** `version` is the one that the page loaded. If it is old, somebody else changed the result. */
    public record Item(

        @NotNull(message = "The applicant is missing")
        Long applicationId,

        @NotNull(message = "Choose a result")
        RoundResultStatus status,

        @Size(max = 2000, message = "Feedback must be 2,000 characters or fewer")
        String feedback,

        @NotNull(message = "The version is missing")
        Integer version

    ) {
    }
}
