package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.enums.Role;
import java.time.LocalDateTime;

public record UserResponse(
    Long id,
    String name,
    String email,
    Role role,
    LocalDateTime createdAt
) {
}
