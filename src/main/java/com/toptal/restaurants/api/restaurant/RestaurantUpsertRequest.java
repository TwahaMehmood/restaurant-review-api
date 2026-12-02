package com.toptal.restaurants.api.restaurant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RestaurantUpsertRequest(
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 2048) String previewImageUrl,
        @NotBlank @Size(max = 10000) String description,
        Double latitude,
        Double longitude,
        @Size(max = 500) String address) {
}
