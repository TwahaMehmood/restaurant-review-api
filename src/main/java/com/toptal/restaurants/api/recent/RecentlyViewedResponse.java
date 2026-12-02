package com.toptal.restaurants.api.recent;

import com.toptal.restaurants.api.restaurant.RestaurantResponse;
import java.time.Instant;

public record RecentlyViewedResponse(Instant viewedAt, RestaurantResponse restaurant) {
}
