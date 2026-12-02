package com.toptal.restaurants;

import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.toptal.restaurants.domain.Restaurant;
import com.toptal.restaurants.domain.UserAccount;
import com.toptal.restaurants.domain.UserRole;
import com.toptal.restaurants.repository.RestaurantRepository;
import com.toptal.restaurants.repository.UserAccountRepository;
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
class ReviewIntegrationTests extends IntegrationTestBase {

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
    @Transactional
    void allowsOnlyReviewersToCreateValidReviewsForExistingRestaurants() throws Exception {
        UUID restaurantId = createRestaurant("Review Target");
        String reviewerToken = registerAndLogin(UserRole.REVIEWER);
        String ownerToken = registerAndLogin(UserRole.OWNER);
        String validReview = reviewBody(restaurantId, "A very good meal.", 5);

        mockMvc.perform(post("/api/v1/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validReview))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validReview))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + reviewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reviewBody(restaurantId, "Invalid rating.", 6)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + reviewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reviewBody(UUID.randomUUID(), "Missing restaurant.", 3)))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + reviewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validReview))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.restaurantId", is(restaurantId.toString())))
                .andExpect(jsonPath("$.reviewText", is("A very good meal.")))
                .andExpect(jsonPath("$.rating", is(5)))
                .andExpect(jsonPath("$.createdAt").exists());

        mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + reviewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validReview))
                .andExpect(status().isConflict());
    }

    @Test
    @Transactional
    void requiresTenNonWhitespaceReviewCharactersAndWholeStarRatings() throws Exception {
        UUID minimumTextRestaurantId = createRestaurant("Minimum Review Text");
        UUID decimalRatingRestaurantId = createRestaurant("Fractional Rating");
        String reviewerToken = registerAndLogin(UserRole.REVIEWER);

        for (String shortText : new String[] {"A", "OK", "  Good  ", "\u00A0".repeat(10)}) {
            mockMvc.perform(post("/api/v1/reviews")
                            .header("Authorization", "Bearer " + reviewerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(reviewBody(minimumTextRestaurantId, shortText, 5)))
                    .andExpect(status().isBadRequest());
        }

        mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + reviewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reviewBody(minimumTextRestaurantId, "  1234567890  ", 5)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reviewText", is("1234567890")));

        for (String decimalRating : new String[] {"3.5", "3.0"}) {
            String fractionalRatingBody = """
                    {"restaurantId":"%s","reviewText":"Fractional ratings are rejected.","rating":%s}
                    """.formatted(decimalRatingRestaurantId, decimalRating);
            mockMvc.perform(post("/api/v1/reviews")
                            .header("Authorization", "Bearer " + reviewerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(fractionalRatingBody))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    @Transactional
    void listsReviewsPubliclyWithPaginationAndReportsCalculatedRestaurantRatings() throws Exception {
        UUID ratedRestaurantId = createRestaurant("Rated Bistro");
        createRestaurant("Unrated Cafe");
        UUID otherRestaurantId = createRestaurant("Other Cafe");
        String firstReviewerToken = registerAndLogin(UserRole.REVIEWER);
        String secondReviewerToken = registerAndLogin(UserRole.REVIEWER);

        createReview(firstReviewerToken, ratedRestaurantId, "Excellent.", 5);
        createReview(secondReviewerToken, ratedRestaurantId, "Enjoyed it.", 3);
        createReview(firstReviewerToken, otherRestaurantId, "Different restaurant.", 1);

        mockMvc.perform(get("/api/v1/reviews").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(3)))
                .andExpect(jsonPath("$.totalPages", is(2)))
                .andExpect(jsonPath("$.content.length()", is(2)));

        mockMvc.perform(get("/api/v1/reviews")
                        .param("restaurantId", ratedRestaurantId.toString())
                        .param("page", "0")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(2)))
                .andExpect(jsonPath("$.totalPages", is(2)))
                .andExpect(jsonPath("$.first", is(true)))
                .andExpect(jsonPath("$.last", is(false)))
                .andExpect(jsonPath("$.content.length()", is(1)));

        mockMvc.perform(get("/api/v1/reviews")
                        .param("restaurantId", ratedRestaurantId.toString())
                        .param("page", "1")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.last", is(true)))
                .andExpect(jsonPath("$.content[0].restaurantId", is(ratedRestaurantId.toString())));

        mockMvc.perform(get("/api/v1/restaurants")
                        .param("title", "Rated Bistro"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].averageRating", is(4.0)))
                .andExpect(jsonPath("$.content[0].reviewCount", is(2)));

        mockMvc.perform(get("/api/v1/restaurants")
                        .param("title", "Unrated Cafe"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].averageRating", nullValue()))
                .andExpect(jsonPath("$.content[0].reviewCount", is(0)));
    }

    private UUID createRestaurant(String title) {
        UserAccount owner = userAccountRepository.saveAndFlush(new UserAccount(
                "owner-" + UUID.randomUUID() + "@example.com",
                passwordEncoder.encode(PASSWORD),
                UserRole.OWNER));
        Restaurant restaurant = new Restaurant(
                owner,
                title,
                "https://example.com/restaurant.jpg",
                52.52,
                13.405,
                "Restaurant description.",
                null);
        return restaurantRepository.saveAndFlush(restaurant).getId();
    }

    private String registerAndLogin(UserRole role) throws Exception {
        String email = role.name().toLowerCase() + "-" + UUID.randomUUID() + "@example.com";
        String registerBody = """
                {"email":"%s","password":"%s","role":"%s"}
                """.formatted(email, PASSWORD, role.name());
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody))
                .andExpect(status().isCreated());

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(email, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode response = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        return response.get("accessToken").asString();
    }

    private void createReview(String token, UUID restaurantId, String reviewText, int rating) throws Exception {
        mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reviewBody(restaurantId, reviewText, rating)))
                .andExpect(status().isCreated());
    }

    private String reviewBody(UUID restaurantId, String reviewText, int rating) {
        return """
                {"restaurantId":"%s","reviewText":"%s","rating":%d}
                """.formatted(restaurantId, reviewText, rating);
    }
}
