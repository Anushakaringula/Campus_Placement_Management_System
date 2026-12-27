package com.iiitbasar.placement.entity;

import com.iiitbasar.placement.dto.BookingRequest;
import com.iiitbasar.placement.enums.BookingStatus;
import com.iiitbasar.placement.enums.DriveMode;
import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** A company's request for a slot. Its details never change after it is sent. */
@Entity
@Table(name = "drive_booking_requests")
public class DriveBookingRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Follows the confirmed drive if it is moved. The requested times below do not. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "slot_id", nullable = false)
    private DriveSlot slot;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", nullable = false, updatable = false)
    private Company company;

    @Column(name = "requested_start_at", nullable = false, updatable = false)
    private LocalDateTime requestedStartAt;

    @Column(name = "requested_end_at", nullable = false, updatable = false)
    private LocalDateTime requestedEndAt;

    @Column(name = "drive_title", nullable = false, updatable = false, length = 150)
    private String driveTitle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private DriveMode mode;

    @Column(name = "expected_participants", nullable = false, updatable = false)
    private Integer expectedParticipants;

    @Column(name = "registration_deadline", nullable = false, updatable = false)
    private LocalDate registrationDeadline;

    @Column(name = "recruitment_rounds", nullable = false, updatable = false, length = 2000)
    private String recruitmentRounds;

    @Column(name = "infrastructure_requirements", updatable = false, length = 2000)
    private String infrastructureRequirements;

    @Column(name = "additional_notes", updatable = false, length = 2000)
    private String additionalNotes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BookingStatus status;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private User reviewedBy;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private LocalDateTime requestedAt;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    protected DriveBookingRequest() {
    }

    public DriveBookingRequest(Company company, DriveSlot slot, BookingRequest request, LocalDateTime now) {
        this.company = company;
        this.slot = slot;
        this.requestedStartAt = slot.getStartAt();
        this.requestedEndAt = slot.getEndAt();
        this.driveTitle = request.driveTitle().trim();
        this.mode = request.mode();
        this.expectedParticipants = request.expectedParticipants();
        this.registrationDeadline = request.registrationDeadline();
        this.recruitmentRounds = request.recruitmentRounds().trim();
        this.infrastructureRequirements = trimToNull(request.infrastructureRequirements());
        this.additionalNotes = trimToNull(request.additionalNotes());
        this.status = BookingStatus.PENDING;
        this.requestedAt = now;
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** `rejectionReason` is null for an approval. */
    public void review(BookingStatus status, String rejectionReason, User reviewer, LocalDateTime now) {
        this.status = status;
        this.rejectionReason = rejectionReason;
        this.reviewedBy = reviewer;
        this.reviewedAt = now;
    }

    public void cancel() {
        this.status = BookingStatus.CANCELLED;
    }

    public void moveTo(DriveSlot slot) {
        this.slot = slot;
    }

    /** Also used by PlacementDriveService, which cancels the request of a cancelled drive. */
    public String auditLabel() {
        return driveTitle + " (" + company.getCompanyName() + ")";
    }

    public Long getId() {
        return id;
    }

    public DriveSlot getSlot() {
        return slot;
    }

    public Company getCompany() {
        return company;
    }

    public LocalDateTime getRequestedStartAt() {
        return requestedStartAt;
    }

    public LocalDateTime getRequestedEndAt() {
        return requestedEndAt;
    }

    public String getDriveTitle() {
        return driveTitle;
    }

    public DriveMode getMode() {
        return mode;
    }

    public Integer getExpectedParticipants() {
        return expectedParticipants;
    }

    public LocalDate getRegistrationDeadline() {
        return registrationDeadline;
    }

    public String getRecruitmentRounds() {
        return recruitmentRounds;
    }

    public String getInfrastructureRequirements() {
        return infrastructureRequirements;
    }

    public String getAdditionalNotes() {
        return additionalNotes;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public LocalDateTime getRequestedAt() {
        return requestedAt;
    }

    public LocalDateTime getReviewedAt() {
        return reviewedAt;
    }
}
