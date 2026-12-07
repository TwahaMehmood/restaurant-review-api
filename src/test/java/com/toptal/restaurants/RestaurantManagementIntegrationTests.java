package com.toptal.restaurants;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.toptal.restaurants.domain.UserRole;
import com.toptal.restaurants.service.AddressNotFoundException;
import com.toptal.restaurants.service.Coordinates;
import com.toptal.restaurants.service.Geocoder;
import com.toptal.restaurants.service.GeocodingException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class RestaurantManagementIntegrationTests extends IntegrationTestBase {

    private static final String PASSWORD = "Password123!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private Geocoder geocoder;

    @Test
    void ownersCanManageOnlyTheirRestaurants() throws Exception {
        String ownerToken = registerAndLogin(UserRole.OWNER);
        String otherOwnerToken = registerAndLogin(UserRole.OWNER);
        String reviewerToken = registerAndLogin(UserRole.REVIEWER);
        String coordinatesBody = restaurantBody(
                "Berlin Bistro",
                "Restaurant description.",
                52.52,
                13.405,
                null);

        mockMvc.perform(post("/api/v1/restaurants")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(coordinatesBody))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/restaurants")
                        .header("Authorization", "Bearer " + reviewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(coordinatesBody))
                .andExpect(status().isForbidden());

        MvcResult createResult = mockMvc.perform(post("/api/v1/restaurants")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(coordinatesBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Berlin Bistro"))
                .andExpect(jsonPath("$.latitude").value(52.52))
                .andExpect(jsonPath("$.longitude").value(13.405))
                .andExpect(jsonPath("$.averageRating").value(nullValue()))
                .andExpect(jsonPath("$.reviewCount").value(0))
                .andReturn();
        String restaurantId = objectMapper
                .readTree(createResult.getResponse().getContentAsString())
                .get("id")
                .asString();

        mockMvc.perform(get("/api/v1/restaurants/{id}", restaurantId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Berlin Bistro"));

        String updateBody = restaurantBody(
                "Updated Bistro",
                "Updated description.",
                52.53,
                13.406,
                null);
        mockMvc.perform(put("/api/v1/restaurants/{id}", restaurantId)
                        .header("Authorization", "Bearer " + reviewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/restaurants/{id}", restaurantId)
                        .header("Authorization", "Bearer " + reviewerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/restaurants/{id}", restaurantId)
                        .header("Authorization", "Bearer " + otherOwnerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(restaurantBody(
                                "Changed by another owner",
                                "Should not be applied.",
                                null,
                                null,
                                "Should not geocode")))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/v1/restaurants/{id}", restaurantId)
                        .header("Authorization", "Bearer " + otherOwnerToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(put("/api/v1/restaurants/{id}", restaurantId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Updated Bistro"))
                .andExpect(jsonPath("$.description").value("Updated description."))
                .andExpect(jsonPath("$.latitude").value(52.53));

        mockMvc.perform(delete("/api/v1/restaurants/{id}", restaurantId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/restaurants/{id}", restaurantId))
                .andExpect(status().isNotFound());
        verifyNoInteractions(geocoder);
    }

    @Test
    void ownersCanPatchOneFieldWithoutResubmittingOtherFields() throws Exception {
        String ownerToken = registerAndLogin(UserRole.OWNER);
        String reviewerToken = registerAndLogin(UserRole.REVIEWER);
        MvcResult createResult = mockMvc.perform(post("/api/v1/restaurants")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(restaurantBody("Original Bistro", "Original description.", 52.52, 13.405, null)))
                .andExpect(status().isCreated())
                .andReturn();
        String restaurantId = objectMapper
                .readTree(createResult.getResponse().getContentAsString())
                .get("id")
                .asString();
        String patchBody = """
                {"title":"Renamed Bistro"}
                """;

        mockMvc.perform(patch("/api/v1/restaurants/{id}", restaurantId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(patchBody))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/v1/restaurants/{id}", restaurantId)
                        .header("Authorization", "Bearer " + reviewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(patchBody))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/restaurants/{id}", restaurantId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(patchBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Renamed Bistro"))
                .andExpect(jsonPath("$.previewImageUrl").value("https://example.com/restaurant.jpg"))
                .andExpect(jsonPath("$.description").value("Original description."))
                .andExpect(jsonPath("$.latitude").value(52.52))
                .andExpect(jsonPath("$.longitude").value(13.405))
                .andExpect(jsonPath("$.address").value(nullValue()));

        mockMvc.perform(patch("/api/v1/restaurants/{id}", restaurantId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        for (String invalidPatchBody : new String[] {
            "{\"title\":\"   \"}",
            "{\"description\":\"   \"}",
            "{\"previewImageUrl\":\"http://example.com/image.jpg\"}"
        }) {
            mockMvc.perform(patch("/api/v1/restaurants/{id}", restaurantId)
                            .header("Authorization", "Bearer " + ownerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(invalidPatchBody))
                    .andExpect(status().isBadRequest());
        }

        verifyNoInteractions(geocoder);
    }

    @Test
    void patchHandlesLocationUpdatesAndAddressClearing() throws Exception {
        String ownerToken = registerAndLogin(UserRole.OWNER);
        when(geocoder.geocode("Old address")).thenReturn(new Coordinates(52.52, 13.405));
        when(geocoder.geocode("New address")).thenReturn(new Coordinates(53.0, 14.0));
        MvcResult createResult = mockMvc.perform(post("/api/v1/restaurants")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(restaurantBody("Location Bistro", "Description.", 52.52, 13.405, null)))
                .andExpect(status().isCreated())
                .andReturn();
        String restaurantId = objectMapper
                .readTree(createResult.getResponse().getContentAsString())
                .get("id")
                .asString();

        mockMvc.perform(patch("/api/v1/restaurants/{id}", restaurantId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"address":"Old address"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.address").value("Old address"));

        mockMvc.perform(patch("/api/v1/restaurants/{id}", restaurantId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Address remains","address":null}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Address remains"))
                .andExpect(jsonPath("$.address").value("Old address"));

        mockMvc.perform(patch("/api/v1/restaurants/{id}", restaurantId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"address":""}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.latitude").value(52.52))
                .andExpect(jsonPath("$.longitude").value(13.405))
                .andExpect(jsonPath("$.address").value(nullValue()));

        mockMvc.perform(patch("/api/v1/restaurants/{id}", restaurantId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"address":" New address "}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.latitude").value(53.0))
                .andExpect(jsonPath("$.longitude").value(14.0))
                .andExpect(jsonPath("$.address").value("New address"));

        mockMvc.perform(patch("/api/v1/restaurants/{id}", restaurantId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"latitude":51.5,"longitude":-0.12}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.latitude").value(51.5))
                .andExpect(jsonPath("$.longitude").value(-0.12))
                .andExpect(jsonPath("$.address").value(nullValue()));

        mockMvc.perform(patch("/api/v1/restaurants/{id}", restaurantId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"latitude":51.5}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(patch("/api/v1/restaurants/{id}", restaurantId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"latitude":51.5,"longitude":-0.12,"address":"Ambiguous address"}
                                """))
                .andExpect(status().isBadRequest());

        verify(geocoder).geocode("Old address");
        verify(geocoder).geocode("New address");
    }

    @Test
    void geocodesAddressesOnCreateAndUpdateAndReportsLookupFailures() throws Exception {
        String ownerToken = registerAndLogin(UserRole.OWNER);
        when(geocoder.geocode("Alexanderplatz, Berlin, Germany"))
                .thenReturn(new Coordinates(52.5219, 13.4132));
        when(geocoder.geocode("Brandenburg Gate, Berlin, Germany"))
                .thenReturn(new Coordinates(52.5163, 13.3777));
        when(geocoder.geocode("Nowhere"))
                .thenThrow(new AddressNotFoundException("No coordinates were found for the supplied address."));
        when(geocoder.geocode("Provider Error"))
                .thenThrow(new GeocodingException(
                        "Address lookup failed.",
                        new IllegalStateException("Provider unavailable.")));
        when(geocoder.geocode("Invalid Coordinates"))
                .thenReturn(new Coordinates(91.0, 13.405));

        MvcResult createResult = mockMvc.perform(post("/api/v1/restaurants")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(restaurantBody(
                                "Address Restaurant",
                                "Description.",
                                null,
                                null,
                                "Alexanderplatz, Berlin, Germany")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.latitude").value(52.5219))
                .andExpect(jsonPath("$.longitude").value(13.4132))
                .andExpect(jsonPath("$.address").value("Alexanderplatz, Berlin, Germany"))
                .andReturn();
        String restaurantId = objectMapper
                .readTree(createResult.getResponse().getContentAsString())
                .get("id")
                .asString();

        mockMvc.perform(put("/api/v1/restaurants/{id}", restaurantId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(restaurantBody(
                                "Updated Address Restaurant",
                                "Updated description.",
                                null,
                                null,
                                "Brandenburg Gate, Berlin, Germany")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.latitude").value(52.5163))
                .andExpect(jsonPath("$.longitude").value(13.3777));

        mockMvc.perform(post("/api/v1/restaurants")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(restaurantBody("Unknown", "Description.", null, null, "Nowhere")))
                .andExpect(status().isUnprocessableContent());

        mockMvc.perform(post("/api/v1/restaurants")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(restaurantBody(
                                "Provider failure",
                                "Description.",
                                null,
                                null,
                                "Provider Error")))
                .andExpect(status().isBadGateway());

        mockMvc.perform(post("/api/v1/restaurants")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(restaurantBody(
                                "Invalid provider coordinates",
                                "Description.",
                                null,
                                null,
                                "Invalid Coordinates")))
                .andExpect(status().isBadGateway());

        verify(geocoder).geocode("Alexanderplatz, Berlin, Germany");
        verify(geocoder).geocode("Brandenburg Gate, Berlin, Germany");
        verify(geocoder).geocode("Nowhere");
        verify(geocoder).geocode("Provider Error");
        verify(geocoder).geocode("Invalid Coordinates");
    }

    @Test
    void rejectsInvalidLocationCombinationsAndOutOfRangeCoordinates() throws Exception {
        String ownerToken = registerAndLogin(UserRole.OWNER);

        mockMvc.perform(post("/api/v1/restaurants")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(restaurantBody("Missing location", "Description.", null, null, null)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/restaurants")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(restaurantBody("Partial location", "Description.", 52.52, null, null)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/restaurants")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(restaurantBody(
                                "Ambiguous location",
                                "Description.",
                                52.52,
                                13.405,
                                "Alexanderplatz")))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/restaurants")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(restaurantBody("Invalid latitude", "Description.", 91.0, 13.405, null)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(geocoder);
    }

    @Test
    void unsupportedPostOnOpenApiDocumentReturnsMethodNotAllowed() throws Exception {
        mockMvc.perform(post("/v3/api-docs"))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void acceptsOnlyAbsoluteHttpsPreviewImageUrls() throws Exception {
        String ownerToken = registerAndLogin(UserRole.OWNER);

        for (String previewImageUrl : new String[] {
            "javascript:alert(1)",
            "http://example.com/image.jpg",
            "https://"
        }) {
            String body = objectMapper.writeValueAsString(new RestaurantPayload(
                    "Invalid image URL",
                    previewImageUrl,
                    "Restaurant description.",
                    52.52,
                    13.405,
                    null));
            mockMvc.perform(post("/api/v1/restaurants")
                            .header("Authorization", "Bearer " + ownerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }

        verifyNoInteractions(geocoder);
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

    private String restaurantBody(
            String title,
            String description,
            Double latitude,
            Double longitude,
            String address) throws Exception {
        return objectMapper.writeValueAsString(
                new RestaurantPayload(
                        title,
                        "https://example.com/restaurant.jpg",
                        description,
                        latitude,
                        longitude,
                        address));
    }

    private record RegisterPayload(String email, String password, UserRole role) {
    }

    private record LoginPayload(String email, String password) {
    }

    private record RestaurantPayload(
            String title,
            String previewImageUrl,
            String description,
            Double latitude,
            Double longitude,
            String address) {
    }
}
