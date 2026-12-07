package com.uptime.dto;

import java.time.Instant;
import java.util.UUID;

import com.uptime.domain.AppUser;

public record UserResponse(UUID id, String email, Instant createdAt) {

    public static UserResponse from(AppUser u) {
        return new UserResponse(u.getId(), u.getEmail(), u.getCreatedAt());
    }
}
