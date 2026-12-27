package com.iiitbasar.placement.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Every round of the job exactly once, in the new order. */
public record RoundOrderRequest(

    @NotNull(message = "Send the new order of the rounds")
    @Size(max = 100, message = "Too many rounds")
    List<@NotNull(message = "A round ID is missing") Long> roundIds

) {
}
