package com.toptal.restaurants.config;

import com.toptal.restaurants.domain.Restaurant;
import com.toptal.restaurants.domain.RestaurantReview;
import com.toptal.restaurants.domain.UserAccount;
import com.toptal.restaurants.domain.UserRole;
import com.toptal.restaurants.repository.RecentlyViewedRestaurantRepository;
import com.toptal.restaurants.repository.RestaurantRepository;
import com.toptal.restaurants.repository.RestaurantReviewRepository;
import com.toptal.restaurants.repository.UserAccountRepository;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(prefix = "app.seed", name = "enabled", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    static final String OWNER_EMAIL = "demo.owner@example.test";
    static final String OWNER_PASSWORD = "LocalOwner123!";
    static final String REVIEWER_EMAIL = "demo.reviewer@example.test";
    static final String REVIEWER_PASSWORD = "LocalReviewer123!";
    static final String SECOND_REVIEWER_EMAIL = "demo.reviewer2@example.test";
    static final String SECOND_REVIEWER_PASSWORD = "LocalReviewerTwo123!";

    private static final String PLACEHOLDER_IMAGE_URL = "https://example.com/images/restaurant.jpg";

    private static final Logger LOGGER = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final UserAccountRepository userAccountRepository;
    private final RestaurantRepository restaurantRepository;
    private final RestaurantReviewRepository reviewRepository;
    private final RecentlyViewedRestaurantRepository recentlyViewedRepository;
    private final PasswordEncoder passwordEncoder;

    public DemoDataSeeder(
            UserAccountRepository userAccountRepository,
            RestaurantRepository restaurantRepository,
            RestaurantReviewRepository reviewRepository,
            RecentlyViewedRestaurantRepository recentlyViewedRepository,
            PasswordEncoder passwordEncoder) {
        this.userAccountRepository = userAccountRepository;
        this.restaurantRepository = restaurantRepository;
        this.reviewRepository = reviewRepository;
        this.recentlyViewedRepository = recentlyViewedRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        UserAccount owner = ensureAccount(OWNER_EMAIL, OWNER_PASSWORD, UserRole.OWNER);
        UserAccount reviewer = ensureAccount(REVIEWER_EMAIL, REVIEWER_PASSWORD, UserRole.REVIEWER);
        UserAccount secondReviewer = ensureAccount(
                SECOND_REVIEWER_EMAIL, SECOND_REVIEWER_PASSWORD, UserRole.REVIEWER);

        Restaurant berlinBistro = ensureRestaurant(
                owner,
                "Alexanderplatz Bistro",
                "https://images.unsplash.com/photo-1517248135467-4c7edcad34c4?auto=format&fit=crop&w=1200&q=80",
                52.5219,
                13.4132,
                "Berlin, Germany");
        Restaurant kreuzbergTable = ensureRestaurant(
                owner,
                "Kreuzberg Table",
                "https://images.unsplash.com/photo-1555939594-58d7cb561ad1?auto=format&fit=crop&w=1200&q=80",
                52.4994,
                13.4031,
                "Kreuzberg, Berlin, Germany");
        Restaurant hamburgGrill = ensureRestaurant(
                owner,
                "Hamburg Harbor Grill",
                "https://images.unsplash.com/photo-1547592180-85f173990554?auto=format&fit=crop&w=1200&q=80",
                53.5461,
                9.9661,
                "Hamburg, Germany");

        ensureReview(berlinBistro, reviewer, "Excellent service and a memorable meal.", 5);
        ensureReview(berlinBistro, secondReviewer, "Great food and a lively atmosphere.", 4);
        ensureReview(kreuzbergTable, reviewer, "Fresh dishes with generous portions.", 4);
        ensureReview(hamburgGrill, secondReviewer, "Enjoyed the seafood and harbor views.", 3);

        recordViewIfMissing(reviewer, berlinBistro);
        recordViewIfMissing(reviewer, kreuzbergTable);
        recordViewIfMissing(reviewer, berlinBistro);
        recordViewIfMissing(secondReviewer, hamburgGrill);

        LOGGER.info("Demo data is ready: 3 accounts, 3 restaurants, 4 reviews, and recent views.");
    }

    private UserAccount ensureAccount(String email, String password, UserRole role) {
        return userAccountRepository.findByEmail(email)
                .map(existing -> {
                    if (existing.getRole() != role || !passwordEncoder.matches(password, existing.getPasswordHash())) {
                        throw new IllegalStateException(
                                "A demo account exists with unexpected credentials: " + email);
                    }
                    return existing;
                })
                .orElseGet(() -> userAccountRepository.saveAndFlush(
                        new UserAccount(email, passwordEncoder.encode(password), role)));
    }

    private Restaurant ensureRestaurant(
            UserAccount owner,
            String title,
            String previewImageUrl,
            double latitude,
            double longitude,
            String address) {
        return restaurantRepository.findByOwner_IdAndTitle(owner.getId(), title)
                .map(existing -> {
                    if (PLACEHOLDER_IMAGE_URL.equals(existing.getPreviewImageUrl())) {
                        existing.updateDetails(
                                existing.getTitle(),
                                previewImageUrl,
                                existing.getLatitude(),
                                existing.getLongitude(),
                                existing.getDescription(),
                                existing.getAddress());
                    }
                    return existing;
                })
                .orElseGet(() -> restaurantRepository.saveAndFlush(new Restaurant(
                        owner,
                        title,
                        previewImageUrl,
                        latitude,
                        longitude,
                        "Demo restaurant for local API testing.",
                        address)));
    }

    private void ensureReview(Restaurant restaurant, UserAccount reviewer, String text, int rating) {
        if (!reviewRepository.existsByRestaurant_IdAndReviewer_Id(restaurant.getId(), reviewer.getId())) {
            reviewRepository.saveAndFlush(new RestaurantReview(restaurant, reviewer, text, rating));
        }
    }

    private void recordViewIfMissing(UserAccount reviewer, Restaurant restaurant) {
        if (!recentlyViewedRepository.existsByReviewer_IdAndRestaurant_Id(
                reviewer.getId(), restaurant.getId())) {
            recentlyViewedRepository.recordView(UUID.randomUUID(), reviewer.getId(), restaurant.getId());
        }
    }
}
