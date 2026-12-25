package com.iiitbasar.placement.entity;

import com.iiitbasar.placement.enums.SlotStatus;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/** A period in the institute's schedule. Slots never overlap, and each lies within one day. */
@Entity
@Table(name = "drive_slots")
public class DriveSlot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Local time in India. The columns have no time zone. The start is included, the end is not. */
    @Column(name = "start_at", nullable = false)
    private LocalDateTime startAt;

    @Column(name = "end_at", nullable = false)
    private LocalDateTime endAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SlotStatus status;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false, updatable = false)
    private User createdBy;

    /** For the TPO only. */
    @Column(length = 500)
    private String notes;

    /** Set exactly while the slot is BLOCKED. */
    @Column(name = "block_reason", length = 255)
    private String blockReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected DriveSlot() {
    }

    public DriveSlot(User createdBy, LocalDateTime now) {
        this.createdBy = createdBy;
        this.status = SlotStatus.AVAILABLE;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void reschedule(LocalDateTime startAt, LocalDateTime endAt, String notes, LocalDateTime now) {
        this.startAt = startAt;
        this.endAt = endAt;
        this.notes = notes;
        this.updatedAt = now;
    }

    /** `blockReason` is null for every status except BLOCKED. */
    public void changeStatus(SlotStatus status, String blockReason, LocalDateTime now) {
        this.status = status;
        this.blockReason = blockReason;
        this.updatedAt = now;
    }

    /** A slot that has begun can no longer be booked, whatever its status. */
    public boolean hasStarted(LocalDateTime now) {
        return !startAt.isAfter(now);
    }

    public Long getId() {
        return id;
    }

    public LocalDateTime getStartAt() {
        return startAt;
    }

    public LocalDateTime getEndAt() {
        return endAt;
    }

    public SlotStatus getStatus() {
        return status;
    }

    public String getNotes() {
        return notes;
    }

    public String getBlockReason() {
        return blockReason;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
