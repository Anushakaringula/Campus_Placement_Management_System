package com.iiitbasar.placement.dto;

import java.util.Map;

/** Same shape as ErrorResponse, plus one message per invalid request field. */
public record ValidationErrorResponse(
    int status,
    String message,
    Map<String, String> errors
) {
}
