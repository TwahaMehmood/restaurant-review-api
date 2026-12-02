package com.toptal.restaurants;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.toptal.restaurants.domain.Restaurant;
import com.toptal.restaurants.domain.UserAccount;
import com.toptal.restaurants.domain.UserRole;
import com.toptal.restaurants.repository.RestaurantRepository;
import com.toptal.restaurants.repository.UserAccountRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class RecentlyViewedIntegrationTests extends IntegrationTestBase {

    private static final String PASSWORD = "Password123!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RestaurantRepository restaurantRepository;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void onlyReviewersCanRecordAndListViewsAndRestaurantsMustExist() throws Exception {
        String ownerToken = registerAndLogin(UserRole.OWNER);
        String reviewerToken = registerAndLogin(UserRole.REVIEWER);
        UUID restaurantId = createRestaurant("Recently Viewed Restaurant");

        mockMvc.perform(post("/api/v1/restaurants/{restaurantId}/views", restaurantId))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/restaurants/{restaurantId}/views", restaurantId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/me/recently-viewed")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/restaurants/{restaurantId}/views", UUID.randomUUID())
                        .header("Authorization", "Bearer " + reviewerToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/me/recently-viewed")
                        .header("Authorization", "Bearer " + reviewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", is(0)));

        mockMvc.perform(post("/api/v1/restaurants/{restaurantId}/views", restaurantId)
                        .header("Authorization", "Bearer " + reviewerToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/me/recently-viewed")
                        .header("Authorization", "Bearer " + reviewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", is(1)))
                .andExpect(jsonPath("$[0].viewedAt").exists())
                .andExpect(jsonPath("$[0].restaurant.id", is(restaurantId.toString())))
                .andExpect(jsonPath("$[0].restaurant.title", is("Recently Viewed Restaurant")));
    }

    @Test
    void listsOnlyTheTenMostRecentDistinctRestaurantsAndRefreshesRepeatedViews() throws Exception {
        String reviewerToken = registerAndLogin(UserRole.REVIEWER);
        List<UUID> restaurantIds = createRestaurants(12);

        String reviewBody = """
                {
                  "restaurantId": "%s",
                  "reviewText": "A memorable visit.",
                  "rating": 4
                }
                """.formatted(restaurantIds.getFirst());
        mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + reviewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reviewBody))
                .andExpect(status().isCreated());

        for (UUID restaurantId : restaurantIds) {
            mockMvc.perform(post("/api/v1/restaurants/{restaurantId}/views", restaurantId)
                            .header("Authorization", "Bearer " + reviewerToken))
                    .andExpect(status().isNoContent());
        }
        mockMvc.perform(post("/api/v1/restaurants/{restaurantId}/views", restaurantIds.getFirst())
                        .header("Authorization", "Bearer " + reviewerToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/me/recently-viewed")
                        .header("Authorization", "Bearer " + reviewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", is(10)))
                .andExpect(jsonPath("$[0].restaurant.title", is("Viewed Restaurant 0")))
                .andExpect(jsonPath("$[0].restaurant.averageRating", is(4.0)))
                .andExpect(jsonPath("$[0].restaurant.reviewCount", is(1)))
                .andExpect(jsonPath("$[9].restaurant.title", is("Viewed Restaurant 3")))
                .andExpect(jsonPath("$[*].restaurant.title", not(hasItem("Viewed Restaurant 1"))))
                .andExpect(jsonPath("$[*].restaurant.title", not(hasItem("Viewed Restaurant 2"))));
    }

    private UUID createRestaurant(String title) {
        return createRestaurants(List.of(title)).getFirst();
    }

    private List<UUID> createRestaurants(int count) {
        List<String> titles = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            titles.add("Viewed Restaurant " + index);
        }
        return createRestaurants(titles);
    }

    private List<UUID> createRestaurants(List<String> titles) {
        UserAccount owner = userAccountRepository.saveAndFlush(new UserAccount(
                "owner-" + UUID.randomUUID() + "@example.com",
                passwordEncoder.encode(PASSWORD),
                UserRole.OWNER));
        List<Restaurant> restaurants = titles.stream()
                .map(title -> new Restaurant(
                        owner,
                        title,
                        "https://example.com/restaurant.jpg",
                        52.52,
                        13.405,
                        "Restaurant description.",
                        null))
                .toList();
        return restaurantRepository.saveAllAndFlush(restaurants).stream()
                .map(Restaurant::getId)
                .toList();
    }

    private String registerAndLogin(UserRole role) throws Exception {
        String email = role.name().toLowerCase() + "-" + UUID.randomUUID() + "@example.com";
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterPayload(email, PASSWORD, role))))
                .andExpect(status().isCreated());

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginPayload(email, PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode response = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        return response.get("accessToken").asString();
    }

    private record RegisterPayload(String email, String password, UserRole role) {
    }

    private record LoginPayload(String email, String password) {
    }
}
