package com.iiitbasar.placement.entity;

import com.iiitbasar.placement.enums.InterviewMode;
import com.iiitbasar.placement.enums.RoundStatus;
import com.iiitbasar.placement.enums.RoundType;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/** One step of a job's recruitment process. A job without rounds works with interviews only. */
@Entity
@Table(name = "recruitment_rounds")
public class RecruitmentRound {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "job_id", nullable = false, updatable = false)
    private Job job;

    /** 1, 2, 3 ... within the job. */
    @Column(name = "sequence_number", nullable = false)
    private Integer sequenceNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private RoundType type;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false)
    private boolean mandatory;

    @Column(columnDefinition = "text")
    private String instructions;

    /** Date and time in India. Null until the company decides it. */
    @Column(name = "scheduled_at")
    private LocalDateTime scheduledAt;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private InterviewMode mode;

    /** Only for OFFLINE rounds. */
    @Column(length = 255)
    private String venue;

    /** Only for ONLINE rounds. */
    @Column(name = "meeting_link", length = 500)
    private String meetingLink;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RoundStatus status;

    @Column(name = "opened_at")
    private LocalDateTime openedAt;

    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    /** The candidates read it. */
    @Column(name = "cancel_reason", length = 500)
    private String cancelReason;

    /** The cancelled round that this one repeats. Usually null. */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "replaces_round_id", updatable = false)
    private RecruitmentRound replaces;

    protected RecruitmentRound() {
    }

    public RecruitmentRound(Job job, int sequenceNumber) {
        this.job = job;
        this.sequenceNumber = sequenceNumber;
        this.status = RoundStatus.PLANNED;
    }

    public void open(LocalDateTime now) {
        moveTo(RoundStatus.OPEN);
        openedAt = now;
    }

    public void publish(LocalDateTime now) {
        moveTo(RoundStatus.PUBLISHED);
        publishedAt = now;
    }

    public void cancel(LocalDateTime now, String reason) {
        moveTo(RoundStatus.CANCELLED);
        cancelledAt = now;
        cancelReason = reason;
    }

    /** The same round again, directly after this one. The company still has to set a date and open it. */
    public RecruitmentRound replacement() {

        RecruitmentRound copy = new RecruitmentRound(job, sequenceNumber + 1);

        copy.type = type;
        copy.name = name;
        copy.mandatory = mandatory;
        copy.instructions = instructions;
        copy.mode = mode;
        copy.venue = venue;
        copy.meetingLink = meetingLink;
        copy.replaces = this;

        return copy;
    }

    public void skip() {
        moveTo(RoundStatus.SKIPPED);
    }

    /** RoundService explains every refusal to the user first. This is the last line of defence. */
    private void moveTo(RoundStatus next) {
        if (!status.canMoveTo(next) || (next == RoundStatus.SKIPPED && mandatory)) {
            throw new IllegalStateException("Round " + id + " cannot move from " + status + " to " + next);
        }
        status = next;
    }

    public String auditLabel() {
        return name + " for " + job.getTitle() + " (" + job.getCompany().getCompanyName() + ")";
    }

    public Long getId() {
        return id;
    }

    public Job getJob() {
        return job;
    }

    public Integer getSequenceNumber() {
        return sequenceNumber;
    }

    public void setSequenceNumber(Integer sequenceNumber) {
        this.sequenceNumber = sequenceNumber;
    }

    public RoundType getType() {
        return type;
    }

    public void setType(RoundType type) {
        this.type = type;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public boolean isMandatory() {
        return mandatory;
    }

    public void setMandatory(boolean mandatory) {
        this.mandatory = mandatory;
    }

    public String getInstructions() {
        return instructions;
    }

    public void setInstructions(String instructions) {
        this.instructions = instructions;
    }

    public LocalDateTime getScheduledAt() {
        return scheduledAt;
    }

    public void setScheduledAt(LocalDateTime scheduledAt) {
        this.scheduledAt = scheduledAt;
    }

    public InterviewMode getMode() {
        return mode;
    }

    public void setMode(InterviewMode mode) {
        this.mode = mode;
    }

    public String getVenue() {
        return venue;
    }

    public void setVenue(String venue) {
        this.venue = venue;
    }

    public String getMeetingLink() {
        return meetingLink;
    }

    public void setMeetingLink(String meetingLink) {
        this.meetingLink = meetingLink;
    }

    public RoundStatus getStatus() {
        return status;
    }

    public LocalDateTime getOpenedAt() {
        return openedAt;
    }

    public LocalDateTime getPublishedAt() {
        return publishedAt;
    }

    public String getCancelReason() {
        return cancelReason;
    }

    public RecruitmentRound getReplaces() {
        return replaces;
    }
}
