package com.iiitbasar.placement.entity;

import com.iiitbasar.placement.enums.Degree;
import com.iiitbasar.placement.enums.PreDegreeQualification;
import com.iiitbasar.placement.enums.VerificationStatus;
import java.time.LocalDateTime;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import org.hibernate.annotations.BatchSize;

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

    /** The text a student typed before standard branches existed. Now it repeats the standard code. */
    @Column(nullable = false, length = 50)
    private String branch;

    /** Null for an older profile whose text is not a known branch. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_code")
    private Branch standardBranch;

    @Column(name = "graduation_year", nullable = false)
    private Integer graduationYear;

    @Column(precision = 4, scale = 2)
    private BigDecimal cgpa;

    // The six fields below are null for profiles that have not provided them.

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Degree degree;

    @Column(name = "tenth_percentage", precision = 5, scale = 2)
    private BigDecimal tenthPercentage;

    @Enumerated(EnumType.STRING)
    @Column(name = "pre_degree_qualification", length = 20)
    private PreDegreeQualification preDegreeQualification;

    @Column(name = "pre_degree_percentage", precision = 5, scale = 2)
    private BigDecimal preDegreePercentage;

    /** Not cleared yet. Never more than totalBacklogs. */
    @Column(name = "active_backlogs")
    private Integer activeBacklogs;

    /** Every backlog so far, including cleared ones. */
    @Column(name = "total_backlogs")
    private Integer totalBacklogs;

    /** Declared by the student. Nobody verifies them. Loaded for 50 students at a time in lists. */
    @ElementCollection
    @CollectionTable(name = "student_skills", joinColumns = @JoinColumn(name = "student_id"))
    @Column(name = "skill", nullable = false, length = 50)
    @BatchSize(size = 50)
    private Set<String> skills = new HashSet<>();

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

    /** The number of the newest resume so far, including deleted ones. */
    @Column(name = "last_resume_version", nullable = false)
    private int lastResumeVersion;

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

    /** The standard code, or the original text if it could not be matched to one. */
    public String getBranch() {
        return standardBranch == null ? branch : standardBranch.getCode();
    }

    public Branch getStandardBranch() {
        return standardBranch;
    }

    public void setStandardBranch(Branch standardBranch) {
        this.standardBranch = standardBranch;
        this.branch = standardBranch.getCode();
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

    public Degree getDegree() {
        return degree;
    }

    public void setDegree(Degree degree) {
        this.degree = degree;
    }

    public BigDecimal getTenthPercentage() {
        return tenthPercentage;
    }

    public void setTenthPercentage(BigDecimal tenthPercentage) {
        this.tenthPercentage = tenthPercentage;
    }

    public PreDegreeQualification getPreDegreeQualification() {
        return preDegreeQualification;
    }

    public BigDecimal getPreDegreePercentage() {
        return preDegreePercentage;
    }

    /** Both or neither, as the database requires. */
    public void setPreDegree(PreDegreeQualification qualification, BigDecimal percentage) {
        this.preDegreeQualification = qualification;
        this.preDegreePercentage = percentage;
    }

    public Integer getActiveBacklogs() {
        return activeBacklogs;
    }

    public Integer getTotalBacklogs() {
        return totalBacklogs;
    }

    /** Both or neither, as the database requires. */
    public void setBacklogs(Integer active, Integer total) {
        this.activeBacklogs = active;
        this.totalBacklogs = total;
    }

    public Set<String> getSkills() {
        return skills;
    }

    /** Changes the managed set, so Hibernate writes only the difference. */
    public void setSkills(Collection<String> skills) {
        this.skills.retainAll(skills);
        this.skills.addAll(skills);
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

    /** The row must be locked. */
    int nextResumeVersion() {
        return ++lastResumeVersion;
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
