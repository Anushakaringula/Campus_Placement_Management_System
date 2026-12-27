package com.iiitbasar.placement.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** The query parameters of the notification list. All are optional. The first page is 0. */
public record NotificationQuery(

    Boolean unread,

    @Min(value = 0, message = "Page cannot be negative")
    @Max(value = 1_000_000, message = "Page is too large")
    Integer page,

    @Min(value = 1, message = "Page size must be at least 1")
    @Max(value = 100, message = "Page size must be 100 or less")
    Integer size
) {

    public NotificationQuery {
        unread = unread != null && unread;
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
    }
}
