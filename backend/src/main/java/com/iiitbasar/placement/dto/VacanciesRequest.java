package com.iiitbasar.placement.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record VacanciesRequest(

    @NotNull(message = "Number of vacancies is required")
    @Min(value = 1, message = "Vacancies must be between 1 and 10,000")
    @Max(value = 10_000, message = "Vacancies must be between 1 and 10,000")
    Integer vacancies

) {
}
