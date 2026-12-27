package com.iiitbasar.placement.dto;

import java.util.List;

public record TpoRecruitmentResponse(
    TpoRecruitmentSummary summary,
    List<TpoRoundResponse> rounds
) {
}
