package com.toptal.restaurants.service;

import com.toptal.restaurants.api.recent.RecentlyViewedResponse;
import com.toptal.restaurants.api.restaurant.RestaurantResponse;
import com.toptal.restaurants.domain.RecentlyViewedRestaurant;
import com.toptal.restaurants.domain.UserAccount;
import com.toptal.restaurants.domain.UserRole;
import com.toptal.restaurants.repository.RecentlyViewedRestaurantRepository;
import com.toptal.restaurants.repository.RestaurantRepository;
import com.toptal.restaurants.repository.UserAccountRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RecentlyViewedService {

    private final RecentlyViewedRestaurantRepository recentlyViewedRepository;
    private final RestaurantRepository restaurantRepository;
    private final UserAccountRepository userAccountRepository;
    private final RestaurantResponseMapper restaurantResponseMapper;

    public RecentlyViewedService(
            RecentlyViewedRestaurantRepository recentlyViewedRepository,
            RestaurantRepository restaurantRepository,
            UserAccountRepository userAccountRepository,
            RestaurantResponseMapper restaurantResponseMapper) {
        this.recentlyViewedRepository = recentlyViewedRepository;
        this.restaurantRepository = restaurantRepository;
        this.userAccountRepository = userAccountRepository;
        this.restaurantResponseMapper = restaurantResponseMapper;
    }

    @Transactional
    public void recordView(UUID restaurantId, UUID reviewerId) {
        UserAccount reviewer = findReviewer(reviewerId);
        restaurantRepository.findById(restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant was not found."));
        recentlyViewedRepository.recordView(UUID.randomUUID(), reviewer.getId(), restaurantId);
    }

    @Transactional(readOnly = true)
    public List<RecentlyViewedResponse> list(UUID reviewerId) {
        UserAccount reviewer = findReviewer(reviewerId);
        List<RecentlyViewedRestaurant> views = recentlyViewedRepository
                .findTop10ByReviewer_IdOrderByViewedAtDescIdDesc(reviewer.getId());
        Map<UUID, RestaurantResponse> responses = restaurantResponseMapper.map(
                views.stream().map(RecentlyViewedRestaurant::getRestaurant).toList());
        return views.stream()
                .map(view -> new RecentlyViewedResponse(
                        view.getViewedAt(),
                        responses.get(view.getRestaurant().getId())))
                .toList();
    }

    private UserAccount findReviewer(UUID reviewerId) {
        UserAccount reviewer = userAccountRepository.findById(reviewerId)
                .orElseThrow(() -> new ResourceNotFoundException("Reviewer account was not found."));
        if (reviewer.getRole() != UserRole.REVIEWER) {
            throw new AccessDeniedException("Only reviewer accounts can access recently viewed restaurants.");
        }
        return reviewer;
    }
}
