package com.toptal.restaurants.api.review;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record CreateReviewRequest(
        @NotNull UUID restaurantId,
        @NotBlank @Size(max = 5000) String reviewText,
        @NotNull @Min(1) @Max(5) Integer rating) {
}
