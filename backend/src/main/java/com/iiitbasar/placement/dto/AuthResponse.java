package com.iiitbasar.placement.dto;

public record AuthResponse(
    String token,
    String tokenType,
    UserResponse user
) {
}