package com.toptal.restaurants.api.auth;

import com.toptal.restaurants.domain.UserRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 4, max = 72) String password,
        @NotNull UserRole role) {
    public RegisterRequest {
        email = email == null ? null : email.trim();
    }
}
