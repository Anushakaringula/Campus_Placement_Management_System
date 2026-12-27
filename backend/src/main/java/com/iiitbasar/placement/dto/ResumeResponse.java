package com.iiitbasar.placement.dto;

import java.time.LocalDateTime;

/** A student's own resume. It can be deleted only while `applications` is 0. */
public record ResumeResponse(
    Long id,
    Integer version,
    String fileName,
    long sizeBytes,
    LocalDateTime uploadedAt,
    boolean isDefault,
    long applications
) {
}
