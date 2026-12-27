package com.iiitbasar.placement.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * The filters of the statistics and reports. All are optional.
 * `from` and `to` choose applications by the day they were sent, and both days are included.
 */
public record AnalyticsQuery(

    /** Only for the TPO. A company always gets its own numbers, whatever it sends here. */
    Long companyId,

    Long jobId,

    /** A code from GET /api/branches, or the own text of an older profile. */
    @Size(max = 100, message = "Branch must be 100 characters or fewer")
    String branch,

    @Min(value = 2000, message = "Graduation year must be between 2000 and 2100")
    @Max(value = 2100, message = "Graduation year must be between 2000 and 2100")
    Integer graduationYear,

    LocalDate from,

    LocalDate to
) {

    @AssertTrue(message = "The first day must not be after the last day")
    public boolean isRangeValid() {
        return from == null || to == null || !from.isAfter(to);
    }
}
