package com.iiitbasar.placement.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The password rules are the same as in RegisterRequest. */
public record ConfirmRegistrationRequest(

    @NotBlank(message = "This reset link is incomplete")
    @Size(max = 100, message = "This reset link is invalid")
    String token,

    @NotBlank(message = "Password is required")
    @Size(min = 8, max = 64, message = "Password must be 8 to 64 characters")
    String password

) {

    /** Keeps the token and the password out of logs. */
    @Override
    public String toString() {
        return "ConfirmRegistrationRequest[hidden]";
    }
}
