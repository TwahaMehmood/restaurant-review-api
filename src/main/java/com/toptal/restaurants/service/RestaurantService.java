package com.toptal.restaurants.service;

import com.toptal.restaurants.api.PageResponse;
import com.toptal.restaurants.api.restaurant.RestaurantResponse;
import com.toptal.restaurants.domain.Restaurant;
import com.toptal.restaurants.repository.RestaurantRatingProjection;
import com.toptal.restaurants.repository.RestaurantRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RestaurantService {

    private static final double METERS_PER_MILE = 1609.344;
    private static final double MAX_RADIUS_MILES = 1000;

    private final RestaurantRepository restaurantRepository;

    public RestaurantService(RestaurantRepository restaurantRepository) {
        this.restaurantRepository = restaurantRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<RestaurantResponse> list(
            String title,
            Double latitude,
            Double longitude,
            Double radiusMiles,
            int page,
            int size) {
        String normalizedTitle = title == null || title.isBlank() ? null : title.trim();
        boolean hasLocationFilter = latitude != null || longitude != null || radiusMiles != null;

        Page<Restaurant> restaurants;
        if (hasLocationFilter) {
            validateLocationFilter(latitude, longitude, radiusMiles);
            restaurants = restaurantRepository.findWithinRadius(
                    normalizedTitle,
                    latitude,
                    longitude,
                    radiusMiles * METERS_PER_MILE,
                    Pagination.unsorted(page, size));
        } else {
            Pageable pageable = Pagination.pageable(page, size);
            restaurants = normalizedTitle == null
                    ? restaurantRepository.findAll(pageable)
                    : restaurantRepository.findByTitleContainingIgnoreCase(normalizedTitle, pageable);
        }
        Map<UUID, RestaurantRatingProjection> ratings = ratingsFor(restaurants.getContent());
        return PageResponse.from(restaurants.map(restaurant -> {
            RestaurantRatingProjection rating = ratings.get(restaurant.getId());
            return RestaurantResponse.from(
                    restaurant,
                    rating == null ? null : rating.getAverageRating(),
                    rating == null ? 0L : rating.getReviewCount());
        }));
    }

    private Map<UUID, RestaurantRatingProjection> ratingsFor(List<Restaurant> restaurants) {
        if (restaurants.isEmpty()) {
            return Map.of();
        }
        return restaurantRepository.findRatingsForRestaurants(
                        restaurants.stream().map(Restaurant::getId).toList())
                .stream()
                .collect(Collectors.toMap(
                        RestaurantRatingProjection::getRestaurantId,
                        Function.identity()));
    }

    private void validateLocationFilter(Double latitude, Double longitude, Double radiusMiles) {
        if (latitude == null || longitude == null || radiusMiles == null) {
            throw new InvalidRequestException(
                    "Latitude, longitude, and radiusMiles must be supplied together.");
        }
        if (!Double.isFinite(latitude) || latitude < -90 || latitude > 90) {
            throw new InvalidRequestException("Latitude must be between -90 and 90.");
        }
        if (!Double.isFinite(longitude) || longitude < -180 || longitude > 180) {
            throw new InvalidRequestException("Longitude must be between -180 and 180.");
        }
        if (!Double.isFinite(radiusMiles) || radiusMiles <= 0 || radiusMiles > MAX_RADIUS_MILES) {
            throw new InvalidRequestException(
                    "Radius must be greater than 0 and no more than " + (int) MAX_RADIUS_MILES + " miles.");
        }
    }
}
