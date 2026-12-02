package com.toptal.restaurants;

import static org.hamcrest.Matchers.is;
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
    void rejectsIncompleteOrOutOfRangePaginationAndRadiusParameters() throws Exception {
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
