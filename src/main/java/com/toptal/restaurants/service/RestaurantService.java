package com.toptal.restaurants.service;

import com.toptal.restaurants.api.PageResponse;
import com.toptal.restaurants.api.restaurant.RestaurantResponse;
import com.toptal.restaurants.domain.Restaurant;
import com.toptal.restaurants.repository.RestaurantRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RestaurantService {

    private static final double METERS_PER_MILE = 1609.344;
    private static final double MAX_RADIUS_MILES = 1000;
    private static final int MAX_PAGE_SIZE = 100;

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
        validatePagination(page, size);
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
                    PageRequest.of(page, size));
        } else {
            Pageable pageable = PageRequest.of(
                    page,
                    size,
                    Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id")));
            restaurants = normalizedTitle == null
                    ? restaurantRepository.findAll(pageable)
                    : restaurantRepository.findByTitleContainingIgnoreCase(normalizedTitle, pageable);
        }
        return PageResponse.from(restaurants.map(RestaurantResponse::from));
    }

    private void validatePagination(int page, int size) {
        if (page < 0) {
            throw new InvalidRequestException("Page must be zero or greater.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidRequestException("Page size must be between 1 and " + MAX_PAGE_SIZE + ".");
        }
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
