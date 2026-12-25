package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.entity.DriveBookingRequest;
import com.iiitbasar.placement.enums.BookingStatus;
import com.iiitbasar.placement.enums.DriveMode;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * For the TPO and the company that sent the request, never for students. The requested times never
 * change. `slotStarted` means it is too late to approve. `drive` is null until approval, and
 * then has the current time and status.
 */
public record BookingResponse(
    Long id,
    String companyName,
    Long slotId,
    LocalDateTime requestedStartAt,
    LocalDateTime requestedEndAt,
    boolean slotStarted,
    String driveTitle,
    DriveMode mode,
    Integer expectedParticipants,
    LocalDate registrationDeadline,
    String recruitmentRounds,
    String infrastructureRequirements,
    String additionalNotes,
    BookingStatus status,
    String rejectionReason,
    LocalDateTime requestedAt,
    LocalDateTime reviewedAt,
    DriveResponse drive
) {

    public static BookingResponse of(DriveBookingRequest booking, LocalDateTime now, DriveResponse drive) {

        return new BookingResponse(
            booking.getId(),
            booking.getCompany().getCompanyName(),
            booking.getSlot().getId(),
            booking.getRequestedStartAt(),
            booking.getRequestedEndAt(),
            !booking.getRequestedStartAt().isAfter(now),
            booking.getDriveTitle(),
            booking.getMode(),
            booking.getExpectedParticipants(),
            booking.getRegistrationDeadline(),
            booking.getRecruitmentRounds(),
            booking.getInfrastructureRequirements(),
            booking.getAdditionalNotes(),
            booking.getStatus(),
            booking.getRejectionReason(),
            booking.getRequestedAt(),
            booking.getReviewedAt(),
            drive
        );
    }
}
