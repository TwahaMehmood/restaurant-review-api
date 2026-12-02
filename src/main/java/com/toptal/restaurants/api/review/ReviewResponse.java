package com.toptal.restaurants.api.review;

import com.toptal.restaurants.domain.RestaurantReview;
import java.time.Instant;
import java.util.UUID;

public record ReviewResponse(
        UUID id,
        UUID restaurantId,
        UUID reviewerId,
        String reviewText,
        int rating,
        Instant createdAt) {

    public static ReviewResponse from(RestaurantReview review) {
        return new ReviewResponse(
                review.getId(),
                review.getRestaurant().getId(),
                review.getReviewer().getId(),
                review.getReviewText(),
                review.getRating(),
                review.getCreatedAt());
    }
}
