package com.iiitbasar.placement.entity;

import com.iiitbasar.placement.enums.InterviewMode;
import com.iiitbasar.placement.enums.InterviewStatus;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.time.LocalDateTime;

/** One interview round. An application can have several. */
@Entity
@Table(name = "interviews")
public class Interview {

    /** For requests without a duration. */
    public static final int DEFAULT_MINUTES = 60;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Never changes, so the application can be found and locked before this row. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false, updatable = false)
    private Application application;

    /** The recruitment round it belongs to. Null for a job without rounds. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "round_id", updatable = false)
    private RecruitmentRound round;

    @Column(name = "round_name", nullable = false, length = 100)
    private String roundName;

    /** Date and time in India. The column has no time zone. */
    @Column(name = "scheduled_at", nullable = false)
    private LocalDateTime scheduledAt;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes = DEFAULT_MINUTES;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InterviewMode mode;

    /** Only for OFFLINE interviews. */
    @Column(length = 255)
    private String venue;

    /** Only for ONLINE interviews. */
    @Column(name = "meeting_link", length = 500)
    private String meetingLink;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private InterviewStatus status;

    /** Internal to the company. Only CompanyInterviewResponse may contain it. */
    @Column(columnDefinition = "text")
    private String feedback;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Interview() {
    }

    public Interview(Application application, RecruitmentRound round) {
        this.application = application;
        this.round = round;
        this.status = InterviewStatus.SCHEDULED;
    }

    /** Also used by ApplicationService, which cancels the interviews of a finished application. */
    public String auditLabel() {
        return roundName + " for " + application.getStudent().getUser().getName()
                + " (" + application.getJob().getCompany().getCompanyName() + ")";
    }

    public Long getId() {
        return id;
    }

    public Application getApplication() {
        return application;
    }

    public RecruitmentRound getRound() {
        return round;
    }

    public String getRoundName() {
        return roundName;
    }

    public void setRoundName(String roundName) {
        this.roundName = roundName;
    }

    public LocalDateTime getScheduledAt() {
        return scheduledAt;
    }

    public void setScheduledAt(LocalDateTime scheduledAt) {
        this.scheduledAt = scheduledAt;
    }

    public int getDurationMinutes() {
        return durationMinutes;
    }

    public void setDurationMinutes(int durationMinutes) {
        this.durationMinutes = durationMinutes;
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

    public InterviewStatus getStatus() {
        return status;
    }

    public void setStatus(InterviewStatus status) {
        this.status = status;
    }

    public String getFeedback() {
        return feedback;
    }

    public void setFeedback(String feedback) {
        this.feedback = feedback;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
