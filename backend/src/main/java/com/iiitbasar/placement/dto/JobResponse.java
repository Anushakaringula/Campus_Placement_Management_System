package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.enums.JobStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Job as seen by its company and by the TPO. `drive` is null for a standalone job. */
public record JobResponse(
    Long id,
    String companyName,
    String title,
    String description,
    String location,
    BigDecimal minimumCgpa,
    Integer graduationYear,
    BigDecimal salary,
    LocalDate applicationDeadline,
    JobStatus status,
    boolean expired,
    LocalDateTime createdAt,
    DriveResponse drive
) {
}
