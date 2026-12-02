package com.toptal.restaurants.repository;

import com.toptal.restaurants.domain.RestaurantReview;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RestaurantReviewRepository extends JpaRepository<RestaurantReview, UUID> {

    Page<RestaurantReview> findByRestaurant_Id(UUID restaurantId, Pageable pageable);

    boolean existsByRestaurant_IdAndReviewer_Id(UUID restaurantId, UUID reviewerId);
}
