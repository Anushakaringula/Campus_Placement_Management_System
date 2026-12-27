package com.iiitbasar.placement.enums;

import static com.iiitbasar.placement.enums.NotificationType.Email.EMAIL;
import static com.iiitbasar.placement.enums.NotificationType.Email.IN_APP_ONLY;
import static com.iiitbasar.placement.enums.NotificationType.Repeat.ONCE;
import static com.iiitbasar.placement.enums.NotificationType.Repeat.REPEATABLE;

/**
 * Every kind of notification: the page it opens, whether it is also emailed, and whether it can
 * happen more than once for the same record. A new module adds its values here. The database
 * needs no change. Never rename or remove a value, because old rows contain its name.
 */
public enum NotificationType {

    // Students
    /** Signed-out students choose their first password there. The page sends everybody else to the dashboard. */
    ACCOUNT_CREATED("/forgot-password", EMAIL, ONCE),
    PROFILE_VERIFIED("/student/profile", IN_APP_ONLY, REPEATABLE),
    PROFILE_RETURNED("/student/profile", EMAIL, REPEATABLE),
    JOB_PUBLISHED("/student/jobs/{id}", IN_APP_ONLY, ONCE),
    APPLICATION_SHORTLISTED("/student/applications/{id}", IN_APP_ONLY, ONCE),
    APPLICATION_SELECTED("/student/applications/{id}", EMAIL, ONCE),
    APPLICATION_REJECTED("/student/applications/{id}", IN_APP_ONLY, ONCE),
    INTERVIEW_SCHEDULED("/student/interviews", EMAIL, ONCE),
    INTERVIEW_RESCHEDULED("/student/interviews", EMAIL, REPEATABLE),
    INTERVIEW_CANCELLED("/student/interviews", EMAIL, ONCE),
    // In the application only: one round can have hundreds of candidates. They open the application.
    ROUND_OPENED("/student/applications/{id}", IN_APP_ONLY, REPEATABLE),
    ROUND_CHANGED("/student/applications/{id}", IN_APP_ONLY, REPEATABLE),
    ROUND_RESULT_PUBLISHED("/student/applications/{id}", IN_APP_ONLY, REPEATABLE),
    ROUND_CANCELLED("/student/applications/{id}", IN_APP_ONLY, REPEATABLE),
    // One student at a time, and it can reopen or end the application.
    ROUND_RESULT_CORRECTED("/student/applications/{id}", EMAIL, REPEATABLE),
    OFFER_RELEASED("/student/offers/{id}", EMAIL, ONCE),
    OFFER_REVOKED("/student/offers/{id}", EMAIL, ONCE),
    OFFER_EXPIRED("/student/offers/{id}", IN_APP_ONLY, ONCE),
    /** Only for students to whom the change makes a difference. There can be hundreds. */
    POLICY_CHANGED("/student/placement-policy", IN_APP_ONLY, REPEATABLE),
    // In the application only: one drive can have hundreds of applicants, and the mail account has a daily limit.
    APPLIED_DRIVE_RESCHEDULED("/student/drives/{id}", IN_APP_ONLY, REPEATABLE),
    APPLIED_DRIVE_VENUE_CHANGED("/student/drives/{id}", IN_APP_ONLY, REPEATABLE),
    APPLIED_DRIVE_CANCELLED("/student/drives/{id}", IN_APP_ONLY, ONCE),

    // Companies
    APPLICATION_RECEIVED("/company/applications/{id}", IN_APP_ONLY, ONCE),
    APPLICATION_WITHDRAWN("/company/applications/{id}", IN_APP_ONLY, ONCE),
    OFFER_ACCEPTED("/company/offers/{id}", IN_APP_ONLY, ONCE),
    OFFER_DECLINED("/company/offers/{id}", IN_APP_ONLY, ONCE),
    /** The company's side of OFFER_EXPIRED. */
    OFFER_UNANSWERED("/company/offers/{id}", IN_APP_ONLY, ONCE),
    BOOKING_APPROVED("/company/booking-requests/{id}", EMAIL, ONCE),
    BOOKING_REJECTED("/company/booking-requests/{id}", EMAIL, ONCE),
    DRIVE_SCHEDULED("/company/drives/{id}", EMAIL, ONCE),
    DRIVE_RESCHEDULED("/company/drives/{id}", EMAIL, REPEATABLE),
    DRIVE_VENUE_CHANGED("/company/drives/{id}", EMAIL, REPEATABLE),
    DRIVE_CANCELLED("/company/drives/{id}", EMAIL, ONCE),

    // Placement office
    PROFILE_SUBMITTED("/tpo/students/{id}", IN_APP_ONLY, ONCE),
    PROFILE_RESUBMITTED("/tpo/students/{id}", IN_APP_ONLY, REPEATABLE),
    BOOKING_REQUESTED("/tpo/booking-requests/{id}", IN_APP_ONLY, ONCE),
    BOOKING_WITHDRAWN("/tpo/booking-requests/{id}", IN_APP_ONLY, ONCE);

    enum Email { EMAIL, IN_APP_ONLY }

    enum Repeat { ONCE, REPEATABLE }

    private final String page;
    private final Email email;
    private final Repeat repeat;

    NotificationType(String page, Email email, Repeat repeat) {
        this.page = page;
        this.email = email;
        this.repeat = repeat;
    }

    /** The frontend page. Built when it is read, so old notifications follow a changed route. */
    public String link(Long resourceId) {
        return page.replace("{id}", resourceId.toString());
    }

    public boolean isEmailed() {
        return email == EMAIL;
    }

    public boolean isRepeatable() {
        return repeat == REPEATABLE;
    }
}
