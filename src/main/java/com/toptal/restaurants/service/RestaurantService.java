package com.toptal.restaurants.service;

import com.toptal.restaurants.api.PageResponse;
import com.toptal.restaurants.api.restaurant.RestaurantResponse;
import com.toptal.restaurants.api.restaurant.RestaurantUpsertRequest;
import com.toptal.restaurants.domain.Restaurant;
import com.toptal.restaurants.domain.UserAccount;
import com.toptal.restaurants.domain.UserRole;
import com.toptal.restaurants.repository.RestaurantRatingProjection;
import com.toptal.restaurants.repository.RestaurantRepository;
import com.toptal.restaurants.repository.UserAccountRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RestaurantService {

    private static final double METERS_PER_MILE = 1609.344;
    private static final double MAX_RADIUS_MILES = 1000;

    private final RestaurantRepository restaurantRepository;
    private final UserAccountRepository userAccountRepository;
    private final CoordinateResolver coordinateResolver;

    public RestaurantService(
            RestaurantRepository restaurantRepository,
            UserAccountRepository userAccountRepository,
            CoordinateResolver coordinateResolver) {
        this.restaurantRepository = restaurantRepository;
        this.userAccountRepository = userAccountRepository;
        this.coordinateResolver = coordinateResolver;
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
            return response(restaurant, rating);
        }));
    }

    @Transactional(readOnly = true)
    public RestaurantResponse get(UUID id) {
        Restaurant restaurant = findRestaurant(id);
        return response(restaurant, ratingsFor(List.of(restaurant)).get(restaurant.getId()));
    }

    @Transactional
    public RestaurantResponse create(RestaurantUpsertRequest request, UUID ownerId) {
        UserAccount owner = findOwner(ownerId);
        Coordinates coordinates = coordinateResolver.resolve(
                request.latitude(), request.longitude(), request.address());
        Restaurant restaurant = new Restaurant(
                owner,
                request.title().trim(),
                request.previewImageUrl().trim(),
                coordinates.latitude(),
                coordinates.longitude(),
                request.description().trim(),
                normalizeAddress(request.address()));
        Restaurant savedRestaurant = restaurantRepository.saveAndFlush(restaurant);
        return response(savedRestaurant, null);
    }

    @Transactional
    public RestaurantResponse update(UUID id, RestaurantUpsertRequest request, UUID ownerId) {
        UserAccount owner = findOwner(ownerId);
        Restaurant restaurant = restaurantRepository.findByIdAndOwner_Id(id, owner.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant was not found."));
        Coordinates coordinates = coordinateResolver.resolve(
                request.latitude(), request.longitude(), request.address());
        restaurant.updateDetails(
                request.title().trim(),
                request.previewImageUrl().trim(),
                coordinates.latitude(),
                coordinates.longitude(),
                request.description().trim(),
                normalizeAddress(request.address()));
        Restaurant savedRestaurant = restaurantRepository.saveAndFlush(restaurant);
        return response(savedRestaurant, ratingsFor(List.of(savedRestaurant)).get(savedRestaurant.getId()));
    }

    @Transactional
    public void delete(UUID id, UUID ownerId) {
        UserAccount owner = findOwner(ownerId);
        Restaurant restaurant = restaurantRepository.findByIdAndOwner_Id(id, owner.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant was not found."));
        restaurantRepository.delete(restaurant);
    }

    private Restaurant findRestaurant(UUID id) {
        return restaurantRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant was not found."));
    }

    private UserAccount findOwner(UUID ownerId) {
        UserAccount owner = userAccountRepository.findById(ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Owner account was not found."));
        if (owner.getRole() != UserRole.OWNER) {
            throw new AccessDeniedException("Only owner accounts can manage restaurants.");
        }
        return owner;
    }

    private Map<UUID, RestaurantRatingProjection> ratingsFor(Collection<Restaurant> restaurants) {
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

    private RestaurantResponse response(Restaurant restaurant, RestaurantRatingProjection rating) {
        return RestaurantResponse.from(
                restaurant,
                rating == null ? null : rating.getAverageRating(),
                rating == null ? 0L : rating.getReviewCount());
    }

    private String normalizeAddress(String address) {
        return address == null || address.isBlank() ? null : address.trim();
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
