package com.toptal.restaurants;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class OpenApiIntegrationTests extends IntegrationTestBase {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void exposesOpenApiDocumentationAndSwaggerUiWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title", is("Restaurant Review API")))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.type", is("http")))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme", is("bearer")))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.bearerFormat", is("JWT")))
                .andExpect(jsonPath("$.paths['/api/v1/reviews'].post.security[0].bearerAuth").exists())
                .andExpect(jsonPath("$.paths['/api/v1/restaurants'].post.security[0].bearerAuth").exists())
                .andExpect(jsonPath("$.paths['/api/v1/restaurants/{id}'].put.security[0].bearerAuth").exists())
                .andExpect(jsonPath("$.paths['/api/v1/restaurants/{id}'].delete.security[0].bearerAuth").exists())
                .andExpect(jsonPath(
                        "$.paths['/api/v1/restaurants/{restaurantId}/views'].post.security[0].bearerAuth")
                        .exists())
                .andExpect(jsonPath("$.paths['/api/v1/me/recently-viewed'].get.security[0].bearerAuth")
                        .exists());

        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML));
    }
}
