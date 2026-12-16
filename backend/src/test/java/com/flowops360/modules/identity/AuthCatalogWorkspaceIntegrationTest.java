package com.flowops360.modules.identity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowops360.modules.catalog.api.CategoryController.UpsertCategoryRequest;
import com.flowops360.modules.catalog.api.ProductController.CreateProductRequest;
import com.flowops360.modules.catalog.api.ProductController.UpdateProductRequest;
import com.flowops360.modules.identity.api.AuthController.ForgotPasswordRequest;
import com.flowops360.modules.identity.api.AuthController.LoginRequest;
import com.flowops360.modules.identity.api.AuthController.RefreshRequest;
import com.flowops360.modules.identity.api.AuthController.RegisterOrganizationRequest;
import com.flowops360.modules.identity.api.AuthController.ResetPasswordRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthCatalogWorkspaceIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void refreshRotationPasswordResetCatalogCrudAndGlobalWorkspaceEndpoints() throws Exception {
        String s = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        String email = "auth7+" + s + "@test.io";

        // 1. Onboard organization & capture initial refreshToken
        MvcResult reg = mockMvc.perform(post("/api/v1/auth/register-organization")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterOrganizationRequest(
                                "CAT-" + s, "Catalog Org " + s, email, "Pass1234!", "Catalog Admin"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andReturn();

        JsonNode authNode = objectMapper.readTree(reg.getResponse().getContentAsString()).path("data");
        String accessToken = authNode.path("accessToken").asText();
        String refresh1 = authNode.path("refreshToken").asText();

        // 2. Refresh token rotates cleanly; replaying revoked refresh1 triggers 401
        MvcResult refRes = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshRequest(refresh1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andReturn();
        String refresh2 = objectMapper.readTree(refRes.getResponse().getContentAsString())
                .path("data").path("refreshToken").asText();
        assertThat(refresh2).isNotEqualTo(refresh1);

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshRequest(refresh1))))
                .andExpect(status().isUnauthorized());

        // 3. Forgot & Reset password flow + verify login with new password
        MvcResult forgotRes = mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ForgotPasswordRequest(email))))
                .andExpect(status().isOk())
                .andReturn();
        String resetToken = objectMapper.readTree(forgotRes.getResponse().getContentAsString())
                .path("data").path("devResetToken").asText();
        assertThat(resetToken).startsWith("RST-");

        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ResetPasswordRequest(resetToken, "NewPass5678!"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, "NewPass5678!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty());

        // 4. Category & Product CRUD + Workspace Search + Notifications
        MvcResult catRes = mockMvc.perform(post("/api/v1/categories")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpsertCategoryRequest("Networking", "Switches", null, true))))
                .andExpect(status().isCreated())
                .andReturn();
        long catId = objectMapper.readTree(catRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        MvcResult prodRes = mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateProductRequest(
                                "NET-" + s, "Core Router X", catId, "High throughput",
                                new BigDecimal("100.00"), new BigDecimal("250.00"),
                                new BigDecimal("0.10"), "UNIT", 5))))
                .andExpect(status().isCreated())
                .andReturn();
        long prodId = objectMapper.readTree(prodRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        mockMvc.perform(put("/api/v1/products/" + prodId)
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateProductRequest(
                                "Core Router Pro", catId, "Updated",
                                new BigDecimal("100.00"), new BigDecimal("275.00"),
                                new BigDecimal("0.10"), "UNIT", 8, true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Core Router Pro"));

        mockMvc.perform(get("/api/v1/workspace/search")
                        .header("Authorization", "Bearer " + accessToken)
                        .param("q", "Router"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].type").value("PRODUCT"));

        mockMvc.perform(get("/api/v1/workspace/notifications")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk());
    }
}
