package com.iiitbasar.placement.enums;

/** Each one comes from an existing table. The calendar stores nothing itself. */
public enum CalendarEventType {
    /** The last day to apply: the earlier one of the job's and its drive's deadline. */
    JOB_DEADLINE,
    /** Stands for its booked slot too. */
    DRIVE,
    ROUND,
    INTERVIEW,
    OFFER_DEADLINE,
    /** Available or blocked. A reserved slot appears as its request, and a booked one as its drive. */
    SLOT,
    /** Waiting for the TPO. It reserves its slot. */
    BOOKING_REQUEST
}
