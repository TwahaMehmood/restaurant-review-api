package com.toptal.restaurants.repository;

import com.toptal.restaurants.domain.RecentlyViewedRestaurant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RecentlyViewedRestaurantRepository
        extends JpaRepository<RecentlyViewedRestaurant, UUID> {

    @Modifying
    @Query(
            value = """
                    INSERT INTO recently_viewed_restaurants (id, reviewer_id, restaurant_id, viewed_at)
                    VALUES (:id, :reviewerId, :restaurantId, clock_timestamp())
                    ON CONFLICT (reviewer_id, restaurant_id)
                    DO UPDATE SET viewed_at = GREATEST(
                        clock_timestamp(),
                        recently_viewed_restaurants.viewed_at + INTERVAL '1 microsecond')
                    """,
            nativeQuery = true)
    void recordView(
            @Param("id") UUID id,
            @Param("reviewerId") UUID reviewerId,
            @Param("restaurantId") UUID restaurantId);

    boolean existsByReviewer_IdAndRestaurant_Id(UUID reviewerId, UUID restaurantId);

    @EntityGraph(attributePaths = "restaurant")
    List<RecentlyViewedRestaurant> findTop10ByReviewer_IdOrderByViewedAtDescIdDesc(UUID reviewerId);
}
