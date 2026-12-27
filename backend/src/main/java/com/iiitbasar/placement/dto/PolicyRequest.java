package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.enums.PlacedStudentRule;
import com.iiitbasar.placement.enums.PlacementStart;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/** The whole policy. PlacementPolicyService checks that the settings fit together. */
public record PolicyRequest(

    /** Of the policy that the page showed. */
    @NotNull(message = "Version is required")
    Long version,

    @NotNull(message = "Choose when a student counts as placed")
    PlacementStart placementStartsAt,

    @NotNull(message = "Choose what placed students can apply for")
    PlacedStudentRule placedStudents,

    /** Null: no limit. */
    @Min(value = 1, message = "The maximum must be between 1 and 20")
    @Max(value = 20, message = "The maximum must be between 1 and 20")
    Integer maximumAcceptedOffers,

    @DecimalMin(value = "0.00", inclusive = false, message = "The minimum salary must be more than 0")
    @Digits(integer = 8, fraction = 2, message = "The minimum salary must be below 10 crore with up to 2 decimals")
    BigDecimal dreamMinimumSalary,

    @DecimalMin(value = "0.00", inclusive = false, message = "The increase must be more than 0%")
    @DecimalMax(value = "1000.00", message = "The increase must be 1000% or less")
    @Digits(integer = 4, fraction = 2, message = "The increase can have up to 2 decimals")
    BigDecimal dreamMinimumIncrease,

    @NotNull(message = "Choose whether verification is required")
    Boolean verificationRequired,

    /** Null or empty: every batch. */
    @Size(max = 20, message = "Choose at most 20 batches")
    List<@NotNull(message = "Batch cannot be empty")
         @Min(value = 2000, message = "Batch must be between 2000 and 2100")
         @Max(value = 2100, message = "Batch must be between 2000 and 2100") Integer> graduationYears
) {

    public PolicyRequest {
        graduationYears = graduationYears == null ? List.of() : graduationYears;
    }
}
