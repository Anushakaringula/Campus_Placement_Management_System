package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.entity.PlacementDrive;
import com.iiitbasar.placement.enums.DriveMode;
import com.iiitbasar.placement.enums.DriveStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Students see this too, so it says nothing about slots or booking requests. `startAt` and `endAt`
 * are null for an older drive without a time. `registrationOpen` is false once the drive has
 * ended or its deadline has passed.
 */
public record DriveResponse(
    Long id,
    String companyName,
    String title,
    LocalDate driveDate,
    LocalDateTime startAt,
    LocalDateTime endAt,
    LocalDate registrationDeadline,
    DriveMode mode,
    String venue,
    DriveStatus status,
    boolean registrationOpen,
    LocalDateTime createdAt
) {

    /** Shared by the drive and job services, so it lives here. */
    public static DriveResponse of(PlacementDrive drive, boolean registrationOpen) {

        return new DriveResponse(
            drive.getId(),
            drive.getCompany().getCompanyName(),
            drive.getTitle(),
            drive.getDriveDate(),
            drive.getStartAt(),
            drive.getEndAt(),
            drive.getRegistrationDeadline(),
            drive.getMode(),
            drive.getVenue(),
            drive.getStatus(),
            registrationOpen,
            drive.getCreatedAt()
        );
    }
}
