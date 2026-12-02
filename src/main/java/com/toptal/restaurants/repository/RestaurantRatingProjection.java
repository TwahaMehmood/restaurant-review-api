package com.toptal.restaurants.repository;

import java.util.UUID;

public interface RestaurantRatingProjection {

    UUID getRestaurantId();

    Double getAverageRating();

    Long getReviewCount();
}
