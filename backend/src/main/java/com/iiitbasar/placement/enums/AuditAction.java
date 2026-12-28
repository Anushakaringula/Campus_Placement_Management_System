package com.iiitbasar.placement.enums;

/**
 * Everything the audit log records. A new module adds its actions here and a label in
 * frontend/src/utils/audit.js. The database needs no change.
 * Never rename or remove a value: old rows contain its name.
 */
public enum AuditAction {
    STUDENT_VERIFIED(AuditResource.STUDENT),
    STUDENT_RETURNED(AuditResource.STUDENT),
    STUDENT_RESUBMITTED(AuditResource.STUDENT),
    STUDENT_IMPORTED(AuditResource.STUDENT),

    COMPANY_CREATED(AuditResource.COMPANY),
    COMPANY_UPDATED(AuditResource.COMPANY),

    JOB_CREATED(AuditResource.JOB),
    JOB_UPDATED(AuditResource.JOB),
    JOB_PUBLISHED(AuditResource.JOB),
    JOB_CLOSED(AuditResource.JOB),
    JOB_VACANCIES_CHANGED(AuditResource.JOB),
    JOB_ROUNDS_REORDERED(AuditResource.JOB),

    SLOT_CREATED(AuditResource.SLOT),
    SLOT_UPDATED(AuditResource.SLOT),
    SLOT_BLOCKED(AuditResource.SLOT),
    SLOT_UNBLOCKED(AuditResource.SLOT),

    BOOKING_REQUESTED(AuditResource.BOOKING_REQUEST),
    BOOKING_APPROVED(AuditResource.BOOKING_REQUEST),
    BOOKING_REJECTED(AuditResource.BOOKING_REQUEST),
    BOOKING_CANCELLED(AuditResource.BOOKING_REQUEST),

    DRIVE_CREATED(AuditResource.DRIVE),
    DRIVE_UPDATED(AuditResource.DRIVE),
    DRIVE_RESCHEDULED(AuditResource.DRIVE),
    DRIVE_STARTED(AuditResource.DRIVE),
    DRIVE_COMPLETED(AuditResource.DRIVE),
    DRIVE_CANCELLED(AuditResource.DRIVE),

    APPLICATION_SUBMITTED(AuditResource.APPLICATION),
    APPLICATION_SHORTLISTED(AuditResource.APPLICATION),
    APPLICATION_SELECTED(AuditResource.APPLICATION),
    APPLICATION_REJECTED(AuditResource.APPLICATION),
    APPLICATION_WITHDRAWN(AuditResource.APPLICATION),
    APPLICATION_REOPENED(AuditResource.APPLICATION),

    INTERVIEW_SCHEDULED(AuditResource.INTERVIEW),
    INTERVIEW_RESCHEDULED(AuditResource.INTERVIEW),
    INTERVIEW_COMPLETED(AuditResource.INTERVIEW),
    INTERVIEW_CANCELLED(AuditResource.INTERVIEW),

    RESUME_UPLOADED(AuditResource.RESUME),
    RESUME_MADE_DEFAULT(AuditResource.RESUME),
    RESUME_DELETED(AuditResource.RESUME),

    ROUND_ADDED(AuditResource.ROUND),
    ROUND_UPDATED(AuditResource.ROUND),
    ROUND_DELETED(AuditResource.ROUND),
    ROUND_OPENED(AuditResource.ROUND),
    ROUND_SKIPPED(AuditResource.ROUND),
    ROUND_RESULTS_SAVED(AuditResource.ROUND),
    ROUND_RESULTS_PUBLISHED(AuditResource.ROUND),
    ROUND_CANCELLED(AuditResource.ROUND),
    ROUND_RESULT_CORRECTED(AuditResource.ROUND),

    OFFER_RELEASED(AuditResource.OFFER),
    OFFER_ACCEPTED(AuditResource.OFFER),
    OFFER_DECLINED(AuditResource.OFFER),
    OFFER_REVOKED(AuditResource.OFFER),
    /** By the system. */
    OFFER_EXPIRED(AuditResource.OFFER),

    POLICY_UPDATED(AuditResource.PLACEMENT_POLICY);

    private final AuditResource resource;

    AuditAction(AuditResource resource) {
        this.resource = resource;
    }

    public AuditResource resource() {
        return resource;
    }
}
