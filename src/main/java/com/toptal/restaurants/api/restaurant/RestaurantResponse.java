package com.toptal.restaurants.api.restaurant;

import com.toptal.restaurants.domain.Restaurant;
import java.time.Instant;
import java.util.UUID;

public record RestaurantResponse(
        UUID id,
        String title,
        String previewImageUrl,
        double latitude,
        double longitude,
        String description,
        String address,
        Instant createdAt,
        Instant updatedAt,
        Double averageRating,
        long reviewCount) {

    public static RestaurantResponse from(Restaurant restaurant, Double averageRating, long reviewCount) {
        return new RestaurantResponse(
                restaurant.getId(),
                restaurant.getTitle(),
                restaurant.getPreviewImageUrl(),
                restaurant.getLatitude(),
                restaurant.getLongitude(),
                restaurant.getDescription(),
                restaurant.getAddress(),
                restaurant.getCreatedAt(),
                restaurant.getUpdatedAt(),
                averageRating,
                reviewCount);
    }
}
