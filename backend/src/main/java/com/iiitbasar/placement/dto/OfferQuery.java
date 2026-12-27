package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.enums.OfferStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/** The query parameters of the TPO's offer list. All are optional. */
public record OfferQuery(

    /** Part of the student's name or roll number. */
    @Size(max = 100, message = "Search text must be 100 characters or fewer")
    String search,

    Long companyId,

    /** A code from GET /api/branches. */
    @Size(max = 100, message = "Branch must be 100 characters or fewer")
    String branch,

    OfferStatus status,

    /** Starts at 0. */
    @Min(value = 0, message = "Page cannot be negative")
    @Max(value = 1_000_000, message = "Page is too large")
    Integer page,

    @Min(value = 1, message = "Page size must be at least 1")
    @Max(value = 100, message = "Page size must be 100 or less")
    Integer size
) {

    public OfferQuery {
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
    }
}
