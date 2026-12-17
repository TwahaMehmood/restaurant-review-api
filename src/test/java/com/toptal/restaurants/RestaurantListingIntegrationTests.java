package com.toptal.restaurants;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RestaurantListingIntegrationTests extends IntegrationTestBase {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RestaurantRepository restaurantRepository;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @Transactional
    void listsRestaurantsPubliclyWithPaginationAndCaseInsensitivePartialTitleSearch() throws Exception {
        createRestaurant("Berlin Bistro", 52.52, 13.405);
        createRestaurant("Berlin Cafe", 52.53, 13.405);
        createRestaurant("Harbor Grill", 53.55, 9.99);

        mockMvc.perform(get("/api/v1/restaurants")
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page", is(0)))
                .andExpect(jsonPath("$.size", is(2)))
                .andExpect(jsonPath("$.totalElements", is(3)))
                .andExpect(jsonPath("$.totalPages", is(2)))
                .andExpect(jsonPath("$.first", is(true)))
                .andExpect(jsonPath("$.last", is(false)))
                .andExpect(jsonPath("$.content.length()", is(2)));

        mockMvc.perform(get("/api/v1/restaurants")
                        .param("title", "bErLiN bIs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(1)))
                .andExpect(jsonPath("$.content[0].title", is("Berlin Bistro")));

        mockMvc.perform(get("/api/v1/restaurants")
                        .param("page", "1")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page", is(1)))
                .andExpect(jsonPath("$.size", is(2)))
                .andExpect(jsonPath("$.totalElements", is(3)))
                .andExpect(jsonPath("$.totalPages", is(2)))
                .andExpect(jsonPath("$.last", is(true)))
                .andExpect(jsonPath("$.content.length()", is(1)))
                .andExpect(jsonPath("$.content[0].title", is("Berlin Bistro")));
    }

    @Test
    @Transactional
    void filtersByRadiusAndCanCombineRadiusWithPartialTitle() throws Exception {
        createRestaurant("Berlin Bistro", 52.52, 13.405);
        createRestaurant("Berlin Cafe", 52.56, 13.405);
        createRestaurant("Brandenburg Bistro", 52.62, 13.405);

        mockMvc.perform(get("/api/v1/restaurants")
                        .param("latitude", "52.52")
                        .param("longitude", "13.405")
                        .param("radiusMiles", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(2)));

        mockMvc.perform(get("/api/v1/restaurants")
                        .param("title", "bistro")
                        .param("latitude", "52.52")
                        .param("longitude", "13.405")
                        .param("radiusMiles", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(1)))
                .andExpect(jsonPath("$.content[0].title", is("Berlin Bistro")));
    }

    @Test
    @Transactional
    void includesRestaurantExactlyAtRadiusBoundary() {
        double centerLatitude = 0.0;
        double centerLongitude = 0.0;
        double restaurantLatitude = 1.0;
        double restaurantLongitude = 0.0;
        createRestaurant("Boundary Restaurant", restaurantLatitude, restaurantLongitude);

        double boundaryDistanceMeters = jdbcTemplate.queryForObject(
                """
                SELECT 6371000.0 * 2 * ASIN(SQRT(LEAST(1.0,
                    POWER(SIN(RADIANS(? - ?) / 2), 2)
                    + COS(RADIANS(?)) * COS(RADIANS(?))
                    * POWER(SIN(RADIANS(? - ?) / 2), 2)
                )))
                """,
                Double.class,
                restaurantLatitude,
                centerLatitude,
                centerLatitude,
                restaurantLatitude,
                restaurantLongitude,
                centerLongitude);

        Page<Restaurant> restaurantsAtBoundary = restaurantRepository.findWithinRadius(
                centerLatitude, centerLongitude, boundaryDistanceMeters, Pageable.unpaged());

        assertEquals(1, restaurantsAtBoundary.getTotalElements());
        assertEquals("Boundary Restaurant", restaurantsAtBoundary.getContent().get(0).getTitle());
    }

    @Test
    @Transactional
    void treatsLikeWildcardsAsLiteralCharactersAndInstallsTrigramIndex() throws Exception {
        createRestaurant("100% Fresh", 52.52, 13.405);
        createRestaurant("100x Fresh", 52.52, 13.405);
        createRestaurant("Wild_card House", 52.52, 13.405);
        createRestaurant("WildXcard House", 52.52, 13.405);

        mockMvc.perform(get("/api/v1/restaurants").param("title", "%"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(1)))
                .andExpect(jsonPath("$.content[0].title", is("100% Fresh")));

        mockMvc.perform(get("/api/v1/restaurants")
                        .param("title", "_")
                        .param("latitude", "52.52")
                        .param("longitude", "13.405")
                        .param("radiusMiles", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(1)))
                .andExpect(jsonPath("$.content[0].title", is("Wild_card House")));

        Boolean indexExists = jdbcTemplate.queryForObject(
                """
                SELECT EXISTS (
                    SELECT 1
                    FROM pg_indexes
                    WHERE schemaname = current_schema()
                      AND indexname = 'restaurants_title_trgm_idx'
                      AND indexdef ILIKE '%USING gin%'
                      AND indexdef ILIKE '%gin_trgm_ops%'
                )
                """,
                Boolean.class);
        assertEquals(Boolean.TRUE, indexExists);
    }

    @Test
    @Transactional
    void rejectsIncompleteOrOutOfRangePaginationAndRadiusParameters() throws Exception {
        mockMvc.perform(get("/api/v1/restaurants").param("page", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("page must be a valid int"));

        mockMvc.perform(get("/api/v1/restaurants").param("page", "-1"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/restaurants").param("size", "101"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/restaurants")
                        .param("latitude", "52.52"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/restaurants")
                        .param("latitude", "91")
                        .param("longitude", "13.405")
                        .param("radiusMiles", "5"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/restaurants")
                        .param("latitude", "52.52")
                        .param("longitude", "13.405")
                        .param("radiusMiles", "1001"))
                .andExpect(status().isBadRequest());
    }

    private void createRestaurant(String title, double latitude, double longitude) {
        String uniqueEmail = "listing-" + UUID.randomUUID() + "@example.com";
        UserAccount owner = userAccountRepository.saveAndFlush(new UserAccount(
                uniqueEmail,
                passwordEncoder.encode("Password123!"),
                UserRole.OWNER));
        restaurantRepository.saveAndFlush(new Restaurant(
                owner,
                title,
                "https://example.com/restaurant.jpg",
                latitude,
                longitude,
                "Restaurant description.",
                null));
    }
}
