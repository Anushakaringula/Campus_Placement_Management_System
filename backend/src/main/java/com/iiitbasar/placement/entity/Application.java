package com.iiitbasar.placement.entity;

import com.iiitbasar.placement.enums.ApplicationStatus;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.time.LocalDateTime;

/** One student's application for one job. */
@Entity
@Table(
    name = "applications",
    uniqueConstraints = @UniqueConstraint(
        name = Application.UNIQUE_STUDENT_JOB,
        columnNames = {"student_id", "job_id"}
    )
)
public class Application {

    /** Name of the database constraint that allows one application per student and job. */
    public static final String UNIQUE_STUDENT_JOB = "unique_student_job";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "job_id", nullable = false, updatable = false)
    private Job job;

    @Generated(event = EventType.INSERT)
    @Column(name = "applied_at", insertable = false, updatable = false)
    private LocalDateTime appliedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ApplicationStatus status;

    /**
     * The exact version that was submitted. It never changes, and it cannot be deleted.
     * An application has this, or a link, or neither.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resume_id", updatable = false)
    private Resume resume;

    /** A link to a page elsewhere. The only kind of resume before uploads existed. */
    @Column(name = "resume_url", length = 255)
    private String resumeUrl;

    /** Only for the company and the TPO. Empty for old rejections without a recorded reason. */
    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rejected_by")
    private User rejectedBy;

    @Column(name = "rejected_at")
    private LocalDateTime rejectedAt;

    protected Application() {
    }

    public Application(Student student, Job job, Resume resume, String resumeUrl) {
        this.student = student;
        this.job = job;
        this.resume = resume;
        this.resumeUrl = resumeUrl;
        this.status = ApplicationStatus.APPLIED;
    }

    public Long getId() {
        return id;
    }

    public Student getStudent() {
        return student;
    }

    public Job getJob() {
        return job;
    }

    public LocalDateTime getAppliedAt() {
        return appliedAt;
    }

    public ApplicationStatus getStatus() {
        return status;
    }

    public void setStatus(ApplicationStatus status) {
        this.status = status;
    }

    public void reject(String reason, User rejectedBy, LocalDateTime rejectedAt) {
        this.status = ApplicationStatus.REJECTED;
        this.rejectionReason = reason;
        this.rejectedBy = rejectedBy;
        this.rejectedAt = rejectedAt;
    }

    /** Takes back a rejection. The audit log keeps what it said. */
    public void reopen() {
        this.status = ApplicationStatus.SHORTLISTED;
        this.rejectionReason = null;
        this.rejectedBy = null;
        this.rejectedAt = null;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public User getRejectedBy() {
        return rejectedBy;
    }

    public LocalDateTime getRejectedAt() {
        return rejectedAt;
    }

    public Resume getResume() {
        return resume;
    }

    public String getResumeUrl() {
        return resumeUrl;
    }
}
