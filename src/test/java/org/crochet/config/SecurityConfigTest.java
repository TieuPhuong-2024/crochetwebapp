package org.crochet.config;

import org.crochet.CrochetApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = CrochetApplication.class)
@ActiveProfiles("test")
class SecurityConfigTest {

    private final WebApplicationContext webApplicationContext;
    private MockMvc mockMvc;

    @Autowired
    SecurityConfigTest(WebApplicationContext webApplicationContext) {
        this.webApplicationContext = webApplicationContext;
    }

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
    }

    @Test
    void publicInfraAndCatalogEndpointsAreAccessibleWithoutAuth() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk());

        mockMvc.perform(head("/"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/api/v1/homes"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/categories"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/video-popup-lists"))
                .andExpect(status().isOk());
    }

    @Test
    void publicInteractionViewEndpointPassesSecurityWithoutAuth() throws Exception {
        mockMvc.perform(post("/api/v1/interactions/view/BLOG/nonexistent"))
                .andExpect(status().isNotFound());
    }

    @Test
    void corsPreflightRequestIsPermittedWithoutAuth() throws Exception {
        mockMvc.perform(options("/api/v1/products")
                        .header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @CsvSource({
            "POST, /api/v1/payments/create",
            "POST, /api/v1/uploads/presigned",
            "GET, /api/v1/notifications",
            "GET, /api/v1/notifications/me",
            "POST, /api/v1/products",
            "POST, /api/v1/some-new-admin-endpoint",
            "GET, /api/v1/auth/me",
            "POST, /api/v1/auth/logout-all",
            "GET, /api/v1/video-popup-lists/manage",
            "GET, /api/v1/users",
            "PUT, /api/v1/user-profile",
            "GET, /api/v1/settings",
            "GET, /api/v1/banner-types",
            "GET, /actuator/metrics"
    })
    void protectedAndUnknownEndpointsReturnUnauthorizedWithoutAuth(String method, String path) throws Exception {
        mockMvc.perform(request(HttpMethod.valueOf(method), path))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$[1].success").value(false))
                .andExpect(jsonPath("$[1].code").value(401));
    }
}
