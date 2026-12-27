package com.iiitbasar.placement.entity;

import com.iiitbasar.placement.enums.RoundResultStatus;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/** One change of a published result. The rows are the history, so they are never changed. */
@Entity
@Table(name = "result_corrections")
public class ResultCorrection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "result_id", nullable = false, updatable = false)
    private RoundResult result;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", nullable = false, updatable = false, length = 20)
    private RoundResultStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, updatable = false, length = 20)
    private RoundResultStatus newStatus;

    /** Internal to the company. The TPO finds it in the audit log. */
    @Column(nullable = false, updatable = false, length = 500)
    private String reason;

    @Column(name = "corrected_at", nullable = false, updatable = false)
    private LocalDateTime correctedAt;

    protected ResultCorrection() {
    }

    public ResultCorrection(
            RoundResult result, RoundResultStatus previousStatus, RoundResultStatus newStatus,
            String reason, LocalDateTime correctedAt) {

        this.result = result;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.reason = reason;
        this.correctedAt = correctedAt;
    }

    public RoundResult getResult() {
        return result;
    }

    public RoundResultStatus getPreviousStatus() {
        return previousStatus;
    }

    public RoundResultStatus getNewStatus() {
        return newStatus;
    }

    public String getReason() {
        return reason;
    }

    public LocalDateTime getCorrectedAt() {
        return correctedAt;
    }
}
