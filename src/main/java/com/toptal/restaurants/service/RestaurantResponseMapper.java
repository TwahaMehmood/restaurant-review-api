package com.toptal.restaurants.service;

import com.toptal.restaurants.api.restaurant.RestaurantResponse;
import com.toptal.restaurants.domain.Restaurant;
import com.toptal.restaurants.repository.RestaurantRatingProjection;
import com.toptal.restaurants.repository.RestaurantRepository;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class RestaurantResponseMapper {

    private final RestaurantRepository restaurantRepository;

    public RestaurantResponseMapper(RestaurantRepository restaurantRepository) {
        this.restaurantRepository = restaurantRepository;
    }

    public Map<UUID, RestaurantResponse> map(Collection<Restaurant> restaurants) {
        if (restaurants.isEmpty()) {
            return Map.of();
        }
        Map<UUID, RestaurantRatingProjection> ratings = restaurantRepository.findRatingsForRestaurants(
                        restaurants.stream().map(Restaurant::getId).toList())
                .stream()
                .collect(Collectors.toMap(
                        RestaurantRatingProjection::getRestaurantId,
                        Function.identity()));
        return restaurants.stream().collect(Collectors.toMap(
                Restaurant::getId,
                restaurant -> {
                    RestaurantRatingProjection rating = ratings.get(restaurant.getId());
                    return RestaurantResponse.from(
                            restaurant,
                            rating == null ? null : rating.getAverageRating(),
                            rating == null ? 0L : rating.getReviewCount());
                }));
    }
}
