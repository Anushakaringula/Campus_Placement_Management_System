package com.iiitbasar.placement.entity;

import com.iiitbasar.placement.enums.EmploymentType;
import com.iiitbasar.placement.enums.OfferStatus;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * One offer to a selected student. The terms are fixed from the moment of the release: they have no
 * setters, and Hibernate never writes them again (updatable = false). To change something, the
 * company revokes the offer and releases a new one, so the history shows both.
 */
@Entity
@Table(name = "offers")
public class Offer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false, updatable = false)
    private Application application;

    @Column(name = "job_title", nullable = false, updatable = false, length = 150)
    private String jobTitle;

    /** In INR. */
    @Column(name = "annual_compensation", nullable = false, updatable = false, precision = 10, scale = 2)
    private BigDecimal annualCompensation;

    @Enumerated(EnumType.STRING)
    @Column(name = "employment_type", nullable = false, updatable = false, length = 30)
    private EmploymentType employmentType;

    @Column(name = "work_location", nullable = false, updatable = false, length = 150)
    private String workLocation;

    @Column(name = "joining_date", nullable = false, updatable = false)
    private LocalDate joiningDate;

    /** The offer can be answered before this moment, not at it. */
    @Column(name = "acceptance_deadline", nullable = false, updatable = false)
    private LocalDateTime acceptanceDeadline;

    @Column(name = "additional_instructions", updatable = false, length = 2000)
    private String additionalInstructions;

    /** The saved status. Outside of this module use statusAt(). */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OfferStatus status;

    @Column(name = "released_at", nullable = false, updatable = false)
    private LocalDateTime releasedAt;

    /** When it was accepted, declined or revoked, or when it expired. */
    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    /** Of the student who declined, or of the company that revoked. */
    @Column(length = 500)
    private String reason;

    protected Offer() {
    }

    public Offer(
            Application application,
            String jobTitle,
            BigDecimal annualCompensation,
            EmploymentType employmentType,
            String workLocation,
            LocalDate joiningDate,
            LocalDateTime acceptanceDeadline,
            String additionalInstructions,
            LocalDateTime releasedAt) {

        this.application = application;
        this.jobTitle = jobTitle;
        this.annualCompensation = annualCompensation;
        this.employmentType = employmentType;
        this.workLocation = workLocation;
        this.joiningDate = joiningDate;
        this.acceptanceDeadline = acceptanceDeadline;
        this.additionalInstructions = additionalInstructions;
        this.releasedAt = releasedAt;
        this.status = OfferStatus.RELEASED;
    }

    /**
     * The status that is true at this moment. The background task saves EXPIRED a little later, and
     * nobody may see or use an offer in between.
     */
    public OfferStatus statusAt(LocalDateTime now) {
        return status == OfferStatus.RELEASED && !now.isBefore(acceptanceDeadline)
                ? OfferStatus.EXPIRED
                : status;
    }

    public void accept(LocalDateTime now) {
        close(OfferStatus.ACCEPTED, now, null);
    }

    public void decline(LocalDateTime now, String reason) {
        close(OfferStatus.DECLINED, now, reason);
    }

    public void revoke(LocalDateTime now, String reason) {
        close(OfferStatus.REVOKED, now, reason);
    }

    /** It ended at the deadline, whenever the background task noticed it. */
    public void expire() {
        close(OfferStatus.EXPIRED, acceptanceDeadline, null);
    }

    private void close(OfferStatus next, LocalDateTime at, String reason) {

        if (!status.canMoveTo(next)) {
            throw new IllegalStateException("Offer " + id + " cannot move from " + status + " to " + next);
        }

        this.status = next;
        this.closedAt = at;
        this.reason = reason;
    }

    public Long getId() {
        return id;
    }

    public Application getApplication() {
        return application;
    }

    public String getJobTitle() {
        return jobTitle;
    }

    public BigDecimal getAnnualCompensation() {
        return annualCompensation;
    }

    public EmploymentType getEmploymentType() {
        return employmentType;
    }

    public String getWorkLocation() {
        return workLocation;
    }

    public LocalDate getJoiningDate() {
        return joiningDate;
    }

    public LocalDateTime getAcceptanceDeadline() {
        return acceptanceDeadline;
    }

    public String getAdditionalInstructions() {
        return additionalInstructions;
    }

    public OfferStatus getStatus() {
        return status;
    }

    public LocalDateTime getReleasedAt() {
        return releasedAt;
    }

    public LocalDateTime getClosedAt() {
        return closedAt;
    }

    public String getReason() {
        return reason;
    }
}
