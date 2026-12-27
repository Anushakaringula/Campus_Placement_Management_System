package com.iiitbasar.placement.entity;

import com.iiitbasar.placement.enums.RoundResultStatus;
import jakarta.persistence.*;

/** One candidate in one round. The database allows only one row for each pair. */
@Entity
@Table(name = "round_results")
public class RoundResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "round_id", nullable = false, updatable = false)
    private RecruitmentRound round;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false, updatable = false)
    private Application application;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RoundResultStatus status;

    /** Internal to the company. Only RoundCandidateResponse may contain it. */
    @Column(columnDefinition = "text")
    private String feedback;

    /** True if this published result ended the application. A correction can then reopen it. */
    @Column(name = "ended_application", nullable = false)
    private boolean endedApplication;

    /** Hibernate increases it with every change. A save from an old page is noticed by it. */
    @Version
    @Column(nullable = false)
    private Integer version;

    protected RoundResult() {
    }

    public RoundResult(RecruitmentRound round, Application application) {
        this.round = round;
        this.application = application;
        this.status = RoundResultStatus.PENDING;
    }

    public Long getId() {
        return id;
    }

    public RecruitmentRound getRound() {
        return round;
    }

    public Application getApplication() {
        return application;
    }

    public RoundResultStatus getStatus() {
        return status;
    }

    public void setStatus(RoundResultStatus status) {
        this.status = status;
    }

    public String getFeedback() {
        return feedback;
    }

    public void setFeedback(String feedback) {
        this.feedback = feedback;
    }

    public boolean hasEndedApplication() {
        return endedApplication;
    }

    public void setEndedApplication(boolean endedApplication) {
        this.endedApplication = endedApplication;
    }

    public Integer getVersion() {
        return version;
    }
}
