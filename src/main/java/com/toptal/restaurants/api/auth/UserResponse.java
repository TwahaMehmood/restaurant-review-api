package com.toptal.restaurants.api.auth;

import com.toptal.restaurants.domain.UserAccount;
import com.toptal.restaurants.domain.UserRole;
import java.time.Instant;
import java.util.UUID;

public record UserResponse(UUID id, String email, UserRole role, Instant createdAt) {

    public static UserResponse from(UserAccount user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getRole(), user.getCreatedAt());
    }
}
