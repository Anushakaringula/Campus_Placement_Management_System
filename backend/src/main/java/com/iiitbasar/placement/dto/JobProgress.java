package com.iiitbasar.placement.dto;

/** The applications of one job. */
public record JobProgress(Long jobId, ApplicationCounts applications) {

    /** For JPQL, which cannot build one record inside another. */
    public JobProgress(
            Long jobId, long total, long pending, long shortlisted, long selected, long rejected, long withdrawn) {

        this(jobId, new ApplicationCounts(total, pending, shortlisted, selected, rejected, withdrawn));
    }
}
