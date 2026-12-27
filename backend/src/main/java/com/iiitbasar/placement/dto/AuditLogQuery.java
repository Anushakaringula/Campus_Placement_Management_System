package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.enums.AuditAction;
import com.iiitbasar.placement.enums.AuditResource;
import com.iiitbasar.placement.enums.AuditSort;
import com.iiitbasar.placement.enums.Role;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/** The query parameters of the audit log. All are optional. Both dates are included. */
public record AuditLogQuery(

    @Size(max = 100, message = "Search text must be 100 characters or fewer")
    String search,

    AuditAction action,

    Role role,

    AuditResource resourceType,

    Long resourceId,

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    LocalDate from,

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    LocalDate to,

    AuditSort sort,

    /** Starts at 0. */
    @Min(value = 0, message = "Page cannot be negative")
    @Max(value = 1_000_000, message = "Page is too large")
    Integer page,

    @Min(value = 1, message = "Page size must be at least 1")
    @Max(value = 100, message = "Page size must be 100 or less")
    Integer size
) {

    public AuditLogQuery {
        sort = sort == null ? AuditSort.NEWEST : sort;
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
    }
}
