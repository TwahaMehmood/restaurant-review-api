package com.toptal.restaurants;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.toptal.restaurants.domain.UserAccount;
import com.toptal.restaurants.repository.UserAccountRepository;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuthIntegrationTests extends IntegrationTestBase {

    private static final String PASSWORD = "Password123!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void registersAccountWithCaseInsensitiveRoleEmailAndHashedPassword() throws Exception {
        String email = "Test-" + UUID.randomUUID() + "@Example.COM";
        String normalizedEmail = email.toLowerCase(Locale.ROOT);
        String body = """
                {
                  "email": "%s",
                  "password": "%s",
                  "role": "owner"
                }
                """.formatted(email, PASSWORD);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email", is(normalizedEmail)))
                .andExpect(jsonPath("$.role", is("OWNER")))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        UserAccount account = userAccountRepository.findByEmail(normalizedEmail).orElseThrow();
        assertTrue(passwordEncoder.matches(PASSWORD, account.getPasswordHash()));
        assertNotEquals(PASSWORD, account.getPasswordHash());
    }

    @Test
    void registersAccountWithNormalizedEmailAndHashedPassword() throws Exception {
        String email = "Test-" + UUID.randomUUID() + "@Example.COM";
        String normalizedEmail = email.toLowerCase(Locale.ROOT);
        String body = """
                {
                  "email": "%s",
                  "password": "%s",
                  "role": "OWNER"
                }
                """.formatted(email, PASSWORD);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email", is(normalizedEmail)))
                .andExpect(jsonPath("$.role", is("OWNER")))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        UserAccount account = userAccountRepository.findByEmail(normalizedEmail).orElseThrow();
        assertTrue(passwordEncoder.matches(PASSWORD, account.getPasswordHash()));
        assertNotEquals(PASSWORD, account.getPasswordHash());
    }

    @Test
    void rejectsDuplicateEmailsAndInvalidRegistrationData() throws Exception {
        String email = "duplicate-" + UUID.randomUUID() + "@example.com";
        String validBody = """
                {"email":"%s","password":"%s","role":"REVIEWER"}
                """.formatted(email, PASSWORD);
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"not-an-email","password":"short","role":"ADMIN"}
                                """))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"abc@gmail.com","password":"short","role":"ADMIN"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", is(
                        "Request body is malformed or contains an invalid value.")));
    }

    @Test
    void rejectsPasswordsThatExceedBcryptUtf8ByteLimit() throws Exception {
        String email = "long-password-" + UUID.randomUUID() + "@example.com";
        String password = "é".repeat(40);
        String body = """
                {"email":"%s","password":"%s","role":"REVIEWER"}
                """.formatted(email, password);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    @Transactional
    void enforcesOwnerAndReviewerAccessRules() throws Exception {
        String ownerEmail = register("OWNER");
        String reviewerEmail = register("REVIEWER");
        String ownerToken = loginToken(ownerEmail, PASSWORD);
        String reviewerToken = loginToken(reviewerEmail, PASSWORD);

        mockMvc.perform(get("/api/v1/restaurants"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/restaurants"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/restaurants")
                        .header("Authorization", "Bearer " + reviewerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/restaurants")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Authorization Test Restaurant",
                                  "previewImageUrl": "https://example.com/image.jpg",
                                  "description": "Authorization test.",
                                  "latitude": 52.52,
                                  "longitude": 13.405
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + reviewerToken))
                .andExpect(status().isBadRequest());
    }

    @Test
    void issuesShortLivedBearerTokensAndRejectsBadCredentials() throws Exception {
        String email = register("REVIEWER");

        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(email, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType", is("Bearer")))
                .andExpect(jsonPath("$.expiresIn", is(3600)))
                .andReturn();
        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        assertEquals(3, response.get("accessToken").asString().split("\\.").length);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(email, "WrongPassword123!")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsTamperedAndExpiredAccessTokens() throws Exception {
        String email = register("OWNER");
        String token = loginToken(email, PASSWORD);
        int signatureStart = token.lastIndexOf('.') + 1;
        char replacement = token.charAt(signatureStart) == 'A' ? 'B' : 'A';
        String tamperedToken = token.substring(0, signatureStart)
                + replacement
                + token.substring(signatureStart + 1);

        mockMvc.perform(post("/api/v1/restaurants")
                        .header("Authorization", "Bearer " + tamperedToken))
                .andExpect(status().isUnauthorized());

        Instant now = Instant.now();
        String expiredToken = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).type("JWT").build(),
                JwtClaimsSet.builder()
                        .issuer("restaurant-review-api")
                        .issuedAt(now.minusSeconds(120))
                        .expiresAt(now.minusSeconds(60))
                        .subject(UUID.randomUUID().toString())
                        .claim("roles", List.of("OWNER"))
                        .build())).getTokenValue();
        mockMvc.perform(post("/api/v1/restaurants")
                        .header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized());
    }

    private String register(String role) throws Exception {
        String email = role.toLowerCase(Locale.ROOT) + "-" + UUID.randomUUID() + "@example.com";
        String body = """
                {"email":"%s","password":"%s","role":"%s"}
                """.formatted(email, PASSWORD, role);
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());
        return email;
    }

    private String loginToken(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(email, password)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken")
                .asString();
    }

    private String loginBody(String email, String password) {
        return """
                {"email":"%s","password":"%s"}
                """.formatted(email, password);
    }
}
