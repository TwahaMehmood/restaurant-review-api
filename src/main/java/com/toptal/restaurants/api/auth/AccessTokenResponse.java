package com.toptal.restaurants.api.auth;

public record AccessTokenResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        UserResponse user) {
}
