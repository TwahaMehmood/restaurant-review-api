package com.toptal.restaurants.repository;

import com.toptal.restaurants.domain.Restaurant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RestaurantRepository extends JpaRepository<Restaurant, UUID> {

    Optional<Restaurant> findByIdAndOwner_Id(UUID id, UUID ownerId);

    Optional<Restaurant> findByOwner_IdAndTitle(UUID ownerId, String title);

    List<Restaurant> findByOwner_Id(UUID ownerId);

    @Query("""
            SELECT review.restaurant.id AS restaurantId,
                   AVG(review.rating) AS averageRating,
                   COUNT(review.id) AS reviewCount
            FROM RestaurantReview review
            WHERE review.restaurant.id IN :restaurantIds
            GROUP BY review.restaurant.id
            """)
    List<RestaurantRatingProjection> findRatingsForRestaurants(
            @Param("restaurantIds") Collection<UUID> restaurantIds);

    @Query(
            value = """
                    SELECT r.*
                    FROM restaurants r
                    WHERE 6371000.0 * 2 * ASIN(SQRT(LEAST(1.0,
                        POWER(SIN(RADIANS(r.latitude - :latitude) / 2), 2)
                        + COS(RADIANS(:latitude)) * COS(RADIANS(r.latitude))
                        * POWER(SIN(RADIANS(r.longitude - :longitude) / 2), 2)
                    ))) <= :radiusMeters
                    ORDER BY r.created_at DESC, r.id
                    """,
            countQuery = """
                    SELECT COUNT(*)
                    FROM restaurants r
                    WHERE 6371000.0 * 2 * ASIN(SQRT(LEAST(1.0,
                        POWER(SIN(RADIANS(r.latitude - :latitude) / 2), 2)
                        + COS(RADIANS(:latitude)) * COS(RADIANS(r.latitude))
                        * POWER(SIN(RADIANS(r.longitude - :longitude) / 2), 2)
                    ))) <= :radiusMeters
                    """,
            nativeQuery = true)
    Page<Restaurant> findWithinRadius(
            @Param("latitude") double latitude,
            @Param("longitude") double longitude,
            @Param("radiusMeters") double radiusMeters,
            Pageable pageable);

    @Query(
            value = """
                    SELECT r.*
                    FROM restaurants r
                    WHERE 6371000.0 * 2 * ASIN(SQRT(LEAST(1.0,
                        POWER(SIN(RADIANS(r.latitude - :latitude) / 2), 2)
                        + COS(RADIANS(:latitude)) * COS(RADIANS(r.latitude))
                        * POWER(SIN(RADIANS(r.longitude - :longitude) / 2), 2)
                    ))) <= :radiusMeters
                    AND LOWER(r.title) LIKE LOWER(:titlePattern) ESCAPE '!'
                    ORDER BY r.created_at DESC, r.id
                    """,
            countQuery = """
                    SELECT COUNT(*)
                    FROM restaurants r
                    WHERE 6371000.0 * 2 * ASIN(SQRT(LEAST(1.0,
                        POWER(SIN(RADIANS(r.latitude - :latitude) / 2), 2)
                        + COS(RADIANS(:latitude)) * COS(RADIANS(r.latitude))
                        * POWER(SIN(RADIANS(r.longitude - :longitude) / 2), 2)
                    ))) <= :radiusMeters
                    AND LOWER(r.title) LIKE LOWER(:titlePattern) ESCAPE '!'
                    """,
            nativeQuery = true)
    Page<Restaurant> findWithinRadiusAndTitle(
            @Param("titlePattern") String titlePattern,
            @Param("latitude") double latitude,
            @Param("longitude") double longitude,
            @Param("radiusMeters") double radiusMeters,
            Pageable pageable);

    @Query(
            value = """
                    SELECT r.*
                    FROM restaurants r
                    WHERE LOWER(r.title) LIKE LOWER(:titlePattern) ESCAPE '!'
                    ORDER BY r.created_at DESC, r.id
                    """,
            countQuery = """
                    SELECT COUNT(*)
                    FROM restaurants r
                    WHERE LOWER(r.title) LIKE LOWER(:titlePattern) ESCAPE '!'
                    """,
            nativeQuery = true)
    Page<Restaurant> findByTitlePattern(
            @Param("titlePattern") String titlePattern,
            Pageable pageable);
}
