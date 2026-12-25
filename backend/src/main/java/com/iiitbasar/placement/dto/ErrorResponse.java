package com.iiitbasar.placement.dto;

public record ErrorResponse(
    int status,
    String message
) {
}