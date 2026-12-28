package com.iiitbasar.placement.entity;

import com.iiitbasar.placement.enums.DriveMode;
import com.iiitbasar.placement.enums.DriveStatus;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "placement_drives")
public class PlacementDrive {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Set once. updatable = false means no later change can move a drive to another company. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", nullable = false, updatable = false)
    private Company company;

    /** Null if nobody gave the drive a name. */
    @Column(length = 150)
    private String title;

    /**
     * Where the drive is in the schedule. A cancelled drive still remembers its slot, but the slot
     * may have been changed or booked again, so the drive keeps its own copy of the times.
     * All three are null only for drives created before slots existed.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "slot_id")
    private DriveSlot slot;

    @Column(name = "start_at")
    private LocalDateTime startAt;

    @Column(name = "end_at")
    private LocalDateTime endAt;

    /** Null if the TPO placed the drive without a request. */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_request_id", updatable = false)
    private DriveBookingRequest bookingRequest;

    @Column(name = "drive_date", nullable = false)
    private LocalDate driveDate;

    /**
     * Applications are accepted up to and including this date. The API always
     * sets it. The column allows null, which means the drive adds no limit.
     */
    @Column(name = "registration_deadline")
    private LocalDate registrationDeadline;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DriveMode mode;

    /** Null for ONLINE drives. */
    @Column(length = 255)
    private String venue;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private DriveStatus status;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    protected PlacementDrive() {
    }

    public PlacementDrive(Company company) {
        this(company, null);
    }

    public PlacementDrive(Company company, DriveBookingRequest bookingRequest) {
        this.company = company;
        this.bookingRequest = bookingRequest;
        this.status = DriveStatus.SCHEDULED;
    }

    /** The only way to set the date, so it always agrees with the slot. */
    public void placeIn(DriveSlot slot) {
        this.slot = slot;
        this.startAt = slot.getStartAt();
        this.endAt = slot.getEndAt();
        this.driveDate = slot.getStartAt().toLocalDate();
    }

    /** For texts about the drive, because the title is optional. */
    public String displayName() {
        return title == null ? "Placement drive" : title;
    }

    public Long getId() {
        return id;
    }

    public Company getCompany() {
        return company;
    }

    public LocalDate getDriveDate() {
        return driveDate;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public DriveSlot getSlot() {
        return slot;
    }

    public LocalDateTime getStartAt() {
        return startAt;
    }

    public LocalDateTime getEndAt() {
        return endAt;
    }

    public DriveBookingRequest getBookingRequest() {
        return bookingRequest;
    }

    public LocalDate getRegistrationDeadline() {
        return registrationDeadline;
    }

    public void setRegistrationDeadline(LocalDate registrationDeadline) {
        this.registrationDeadline = registrationDeadline;
    }

    public DriveMode getMode() {
        return mode;
    }

    public void setMode(DriveMode mode) {
        this.mode = mode;
    }

    public String getVenue() {
        return venue;
    }

    public void setVenue(String venue) {
        this.venue = venue;
    }

    public DriveStatus getStatus() {
        return status;
    }

    public void setStatus(DriveStatus status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
