package com.iiitbasar.placement.dto;

/**
 * Students are only told about the drives they can open: scheduled and ongoing.
 * `nextInterview` is null when nothing is coming up.
 */
public record StudentDashboardResponse(
    ApplicationCounts applications,
    long scheduledDrives,
    long ongoingDrives,
    long upcomingInterviews,
    long pendingOffers,
    StudentInterviewResponse nextInterview
) {
}
