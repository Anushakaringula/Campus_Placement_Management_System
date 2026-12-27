package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.entity.PlacementPolicy;
import com.iiitbasar.placement.enums.PlacedStudentRule;
import com.iiitbasar.placement.enums.PlacementStart;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** `updatedAt` is null if the policy was never changed. `updatedBy` is only for the TPO. */
public record PolicyResponse(
    PlacementStart placementStartsAt,
    PlacedStudentRule placedStudents,
    Integer maximumAcceptedOffers,
    BigDecimal dreamMinimumSalary,
    BigDecimal dreamMinimumIncrease,
    boolean verificationRequired,
    List<Integer> graduationYears,
    long version,
    LocalDateTime updatedAt,
    String updatedBy
) {

    public static PolicyResponse forTpo(PlacementPolicy policy) {
        return of(policy, policy.getUpdatedBy() == null ? null : policy.getUpdatedBy().getName());
    }

    public static PolicyResponse forStudent(PlacementPolicy policy) {
        return of(policy, null);
    }

    private static PolicyResponse of(PlacementPolicy policy, String updatedBy) {
        return new PolicyResponse(
            policy.getPlacementStartsAt(),
            policy.getPlacedStudents(),
            policy.getMaximumAcceptedOffers(),
            policy.getDreamMinimumSalary(),
            policy.getDreamMinimumIncrease(),
            policy.isVerificationRequired(),
            policy.getGraduationYears().stream().sorted().toList(),
            policy.getVersion(),
            policy.getUpdatedAt(),
            updatedBy
        );
    }
}
