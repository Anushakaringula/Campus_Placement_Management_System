package com.iiitbasar.placement.dto;

import java.util.List;

/** The process of one job. `lockedReason` is null while rounds can be added, removed and moved. */
public record RecruitmentResponse(
    Long jobId,
    String jobTitle,
    String lockedReason,
    List<RoundResponse> rounds
) {
}
