package com.toptal.restaurants;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.toptal.restaurants.config.DemoDataSeeder;
import com.toptal.restaurants.domain.UserRole;
import com.toptal.restaurants.repository.RecentlyViewedRestaurantRepository;
import com.toptal.restaurants.repository.RestaurantRepository;
import com.toptal.restaurants.repository.RestaurantReviewRepository;
import com.toptal.restaurants.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootTest(properties = "app.seed.enabled=true")
@Import(TestcontainersConfiguration.class)
class DemoDataSeederIntegrationTests extends IntegrationTestBase {

    private static final String OWNER_EMAIL = "demo.owner@example.test";
    private static final String OWNER_PASSWORD = "LocalOwner123!";
    private static final String REVIEWER_EMAIL = "demo.reviewer@example.test";
    private static final String REVIEWER_PASSWORD = "LocalReviewer123!";
    private static final String SECOND_REVIEWER_EMAIL = "demo.reviewer2@example.test";
    private static final String SECOND_REVIEWER_PASSWORD = "LocalReviewerTwo123!";

    @Autowired
    private DemoDataSeeder demoDataSeeder;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private RestaurantRepository restaurantRepository;

    @Autowired
    private RestaurantReviewRepository reviewRepository;

    @Autowired
    private RecentlyViewedRestaurantRepository recentlyViewedRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void seedsDemoDataAndIsIdempotent() throws Exception {
        var owner = userAccountRepository.findByEmail(OWNER_EMAIL).orElseThrow();
        var reviewer = userAccountRepository.findByEmail(REVIEWER_EMAIL).orElseThrow();
        var secondReviewer = userAccountRepository.findByEmail(SECOND_REVIEWER_EMAIL).orElseThrow();

        assertEquals(UserRole.OWNER, owner.getRole());
        assertEquals(UserRole.REVIEWER, reviewer.getRole());
        assertTrue(passwordEncoder.matches(OWNER_PASSWORD, owner.getPasswordHash()));
        assertTrue(passwordEncoder.matches(REVIEWER_PASSWORD, reviewer.getPasswordHash()));
        assertTrue(passwordEncoder.matches(SECOND_REVIEWER_PASSWORD, secondReviewer.getPasswordHash()));
        assertEquals(3, restaurantRepository.findByOwner_Id(owner.getId()).size());
        assertEquals(4, reviewRepository.count());
        assertEquals(3, recentlyViewedRepository.count());

        ApplicationArguments arguments = new DefaultApplicationArguments(new String[0]);
        demoDataSeeder.run(arguments);

        assertEquals(3, restaurantRepository.findByOwner_Id(owner.getId()).size());
        assertEquals(4, reviewRepository.count());
        assertEquals(3, recentlyViewedRepository.count());
    }
}
