package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.entity.DriveBookingRequest;
import com.iiitbasar.placement.entity.DriveSlot;
import com.iiitbasar.placement.entity.PlacementDrive;
import com.iiitbasar.placement.enums.SlotStatus;

import java.time.LocalDateTime;

/**
 * A slot as seen by the TPO. `started` means it can no longer be booked. The last three fields
 * say who holds it: a RESERVED slot has a pending request, a BOOKED one has a drive.
 */
public record SlotResponse(
    Long id,
    LocalDateTime startAt,
    LocalDateTime endAt,
    SlotStatus status,
    boolean started,
    String notes,
    String blockReason,
    LocalDateTime createdAt,
    LocalDateTime updatedAt,
    String companyName,
    Long bookingRequestId,
    Long driveId
) {

    /** `pending` and `drive` are null when there is none. */
    public static SlotResponse of(
            DriveSlot slot,
            LocalDateTime now,
            DriveBookingRequest pending,
            PlacementDrive drive) {

        String companyName = null;

        if (drive != null) {
            companyName = drive.getCompany().getCompanyName();
        } else if (pending != null) {
            companyName = pending.getCompany().getCompanyName();
        }

        return new SlotResponse(
            slot.getId(),
            slot.getStartAt(),
            slot.getEndAt(),
            slot.getStatus(),
            slot.hasStarted(now),
            slot.getNotes(),
            slot.getBlockReason(),
            slot.getCreatedAt(),
            slot.getUpdatedAt(),
            companyName,
            pending == null ? null : pending.getId(),
            drive == null ? null : drive.getId()
        );
    }
}
