package com.iiitbasar.placement.dto;

public record CompanyDashboardResponse(
    JobCounts jobs,
    ApplicationCounts applications,
    DriveCounts drives,
    long pendingBookings,
    InterviewCounts interviews
) {
}
