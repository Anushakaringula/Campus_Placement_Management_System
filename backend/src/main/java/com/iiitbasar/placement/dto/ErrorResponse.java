package com.iiitbasar.placement.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/** `requestId` is only there for an error that should not happen, so the user can name it in a report. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(
    int status,
    String message,
    String requestId
) {

    public ErrorResponse(int status, String message) {
        this(status, message, null);
    }
}
