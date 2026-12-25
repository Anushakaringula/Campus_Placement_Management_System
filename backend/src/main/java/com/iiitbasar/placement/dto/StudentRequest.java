package com.iiitbasar.placement.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record StudentRequest(

    @NotBlank(message = "Roll number is required")
    @Size(max = 30)
    String rollNumber,

    @NotBlank(message = "Branch is required")
    @Size(max = 50)
    String branch,

    @NotNull(message = "Graduation year is required")
    @Min(2000)
    @Max(2100)
    Integer graduationYear,

    @NotNull(message = "CGPA is required")
    @DecimalMin("0.00")
    @DecimalMax("10.00")
    @Digits(integer = 2, fraction = 2)
    BigDecimal cgpa,

    @Pattern(
        regexp = "^[0-9]{10}$",
        message = "Phone number must contain 10 digits"
    )
    String phoneNumber

) {
}