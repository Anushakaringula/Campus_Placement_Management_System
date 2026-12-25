package com.iiitbasar.placement.entity;

import com.iiitbasar.placement.enums.VerificationStatus;
import java.time.LocalDateTime;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "students")
public class Student {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "user_id",
        nullable = false,
        unique = true
    )
    private User user;

    @Column(name = "roll_number", nullable = false,
            unique = true, length = 30)
    private String rollNumber;

    @Column(nullable = false, length = 50)
    private String branch;

    @Column(name = "graduation_year", nullable = false)
    private Integer graduationYear;

    @Column(precision = 4, scale = 2)
    private BigDecimal cgpa;

    @Column(name = "phone_number", length = 15)
    private String phoneNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 20)
    private VerificationStatus verificationStatus = VerificationStatus.PENDING;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    /** The TPO user who made the last decision. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private User reviewedBy;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    public Student() {
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public String getRollNumber() {
        return rollNumber;
    }

    public void setRollNumber(String rollNumber) {
        this.rollNumber = rollNumber;
    }

    public String getBranch() {
        return branch;
    }

    public void setBranch(String branch) {
        this.branch = branch;
    }

    public Integer getGraduationYear() {
        return graduationYear;
    }

    public void setGraduationYear(Integer graduationYear) {
        this.graduationYear = graduationYear;
    }

    public BigDecimal getCgpa() {
        return cgpa;
    }

    public void setCgpa(BigDecimal cgpa) {
        this.cgpa = cgpa;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public void setPhoneNumber(String phoneNumber) {
        this.phoneNumber = phoneNumber;
    }

    public VerificationStatus getVerificationStatus() {
        return verificationStatus;
    }

    public LocalDateTime getReviewedAt() {
        return reviewedAt;
    }

    public User getReviewedBy() {
        return reviewedBy;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    // The review columns must always agree with each other (the database checks
    // this too), so they change together here instead of through setters.

    public void markVerified(User reviewer, LocalDateTime when) {
        setReview(VerificationStatus.VERIFIED, reviewer, when, null);
    }

    public void markRejected(User reviewer, LocalDateTime when, String reason) {
        setReview(VerificationStatus.REJECTED, reviewer, when, reason);
    }

    public void markPending() {
        setReview(VerificationStatus.PENDING, null, null, null);
    }

    private void setReview(
            VerificationStatus status,
            User reviewer,
            LocalDateTime when,
            String reason) {

        this.verificationStatus = status;
        this.reviewedBy = reviewer;
        this.reviewedAt = when;
        this.rejectionReason = reason;
    }
}
