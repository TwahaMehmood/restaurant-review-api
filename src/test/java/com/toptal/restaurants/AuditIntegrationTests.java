package com.toptal.restaurants;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.toptal.restaurants.domain.AuditAction;
import com.toptal.restaurants.domain.AuditEvent;
import com.toptal.restaurants.repository.AuditEventRepository;
import com.toptal.restaurants.repository.UserAccountRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuditIntegrationTests extends IntegrationTestBase {

    private static final String PASSWORD = "Password123!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AuditEventRepository auditEventRepository;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Test
    void recordsRegistrationRestaurantChangesAndReviewWithRequestCorrelationIds() throws Exception {
        String ownerEmail = register("OWNER", "audit-owner-register");
        String reviewerEmail = register("REVIEWER", "audit-reviewer-register");
        UUID ownerId = userAccountRepository.findByEmail(ownerEmail).orElseThrow().getId();
        UUID reviewerId = userAccountRepository.findByEmail(reviewerEmail).orElseThrow().getId();

        assertAudit(
                "audit-owner-register",
                AuditAction.ACCOUNT_REGISTERED,
                ownerId,
                "USER",
                ownerId);
        assertAudit(
                "audit-reviewer-register",
                AuditAction.ACCOUNT_REGISTERED,
                reviewerId,
                "USER",
                reviewerId);

        String ownerToken = login(ownerEmail);
        String reviewerToken = login(reviewerEmail);
        MvcResult createResult = mockMvc.perform(post("/api/v1/restaurants")
                        .header("Authorization", "Bearer " + ownerToken)
                        .header("X-Correlation-ID", "audit-restaurant-create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(restaurantBody("Audit Bistro", "Initial description.")))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-Correlation-ID", "audit-restaurant-create"))
                .andReturn();
        UUID restaurantId = UUID.fromString(objectMapper.readTree(
                        createResult.getResponse().getContentAsString())
                .get("id")
                .asString());
        assertAudit(
                "audit-restaurant-create",
                AuditAction.RESTAURANT_CREATED,
                ownerId,
                "RESTAURANT",
                restaurantId);

        MvcResult reviewResult = mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + reviewerToken)
                        .header("X-Correlation-ID", "audit-review-create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"restaurantId":"%s","reviewText":"Great meal.","rating":5}
                                """.formatted(restaurantId)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID reviewId = UUID.fromString(objectMapper.readTree(
                        reviewResult.getResponse().getContentAsString())
                .get("id")
                .asString());
        assertAudit(
                "audit-review-create",
                AuditAction.REVIEW_CREATED,
                reviewerId,
                "REVIEW",
                reviewId);

        mockMvc.perform(put("/api/v1/restaurants/{id}", restaurantId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .header("X-Correlation-ID", "audit-restaurant-update")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(restaurantBody("Audit Bistro Updated", "Updated description.")))
                .andExpect(status().isOk());
        assertAudit(
                "audit-restaurant-update",
                AuditAction.RESTAURANT_UPDATED,
                ownerId,
                "RESTAURANT",
                restaurantId);

        mockMvc.perform(delete("/api/v1/restaurants/{id}", restaurantId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .header("X-Correlation-ID", "audit-restaurant-delete"))
                .andExpect(status().isNoContent());
        assertAudit(
                "audit-restaurant-delete",
                AuditAction.RESTAURANT_DELETED,
                ownerId,
                "RESTAURANT",
                restaurantId);
    }

    private String register(String role, String correlationId) throws Exception {
        String email = role.toLowerCase() + "-" + UUID.randomUUID() + "@example.test";
        mockMvc.perform(post("/api/v1/auth/register")
                        .header("X-Correlation-ID", correlationId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s","role":"%s"}
                                """.formatted(email, PASSWORD, role)))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-Correlation-ID", correlationId));
        return email;
    }

    private String login(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(email, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        return response.get("accessToken").asString();
    }

    private String restaurantBody(String title, String description) {
        return """
                {
                  "title": "%s",
                  "previewImageUrl": "https://example.com/image.jpg",
                  "description": "%s",
                  "latitude": 52.52,
                  "longitude": 13.405
                }
                """.formatted(title, description);
    }

    private AuditEvent assertAudit(
            String correlationId,
            AuditAction action,
            UUID actorId,
            String targetType,
            UUID targetId) {
        List<AuditEvent> events = auditEventRepository
                .findByCorrelationIdOrderByOccurredAtAsc(correlationId);
        assertEquals(1, events.size());
        AuditEvent event = events.getFirst();
        assertEquals(action, event.getAction());
        assertEquals(actorId, event.getActorUserId());
        assertEquals(targetType, event.getTargetType());
        assertEquals(targetId, event.getTargetId());
        return event;
    }
}
