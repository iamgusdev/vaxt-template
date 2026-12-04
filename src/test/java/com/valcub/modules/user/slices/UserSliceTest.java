package com.valcub.modules.user.slices;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.port.TokenProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;
import java.util.Set;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class UserSliceTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenProvider tokenProvider;

    @Autowired
    ObjectMapper objectMapper;

    @Test
    void userLifecycleSlicesWorkEndToEnd() throws Exception {
        String token = tokenProvider.createToken(
                new CurrentUser(1L, "admin", Set.of("ADMIN"), Map.of())
        );

        // 1. Organization tree & options
        mockMvc.perform(get("/system/users/tree")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].item.id").value("org-root"));

        mockMvc.perform(get("/system/users/options/organizations/create")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].id").value("org-root"));

        // 2. Create user
        MvcResult createRes = mockMvc.perform(post("/system/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "alice_slice",
                                  "fullName": "Alice Slice",
                                  "organizationId": "org-root",
                                  "enabled": true,
                                  "mobile": "13800001111",
                                  "email": "alice_slice@valcub.com",
                                  "password": "Password@123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();

        String userId = objectMapper.readTree(createRes.getResponse().getContentAsString())
                .path("data").asText();

        // Duplicate username rejected
        mockMvc.perform(post("/system/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "alice_slice",
                                  "fullName": "Alice Dup",
                                  "organizationId": "org-root",
                                  "enabled": true,
                                  "password": "Password@123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("BIZ_USER_USERNAME_DUPLICATE"));

        // 3. List users & capture revision
        MvcResult listRes = mockMvc.perform(get("/system/users")
                        .param("q", "alice_slice")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.items[0].username").value("alice_slice"))
                .andReturn();

        JsonNode firstItem = objectMapper.readTree(listRes.getResponse().getContentAsString())
                .path("data").path("items").get(0);
        long revision = firstItem.path("revision").asLong();

        // 4. Update user with current revision, then fail on stale revision
        mockMvc.perform(post("/system/users/{id}", userId)
                        .param("revision", String.valueOf(revision))
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Alice Updated",
                                  "organizationId": "org-root",
                                  "mobile": "13900002222",
                                  "email": "alice_updated@valcub.com"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(post("/system/users/{id}", userId)
                        .param("revision", String.valueOf(revision))
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Alice Stale",
                                  "organizationId": "org-root"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("BIZ_USER_REVISION_CONFLICT"));

        // 5. Toggle status (disable created user, protect self)
        mockMvc.perform(post("/system/users/{id}/status", userId)
                        .param("revision", String.valueOf(revision + 1))
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\": false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(post("/system/users/1/status")
                        .param("revision", String.valueOf(revision + 2))
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\": false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("BIZ_USER_SELF_PROTECTION"));

        // 6. Change password (mismatch rejected, match accepted)
        mockMvc.perform(post("/system/users/{id}/password", userId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "password": "NewPassword@123",
                                  "confirmPassword": "WrongPassword@123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("BIZ_USER_PASSWORD_MISMATCH"));

        mockMvc.perform(post("/system/users/{id}/password", userId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "password": "NewPassword@123",
                                  "confirmPassword": "NewPassword@123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // 7. Delete (protect self, delete created user)
        mockMvc.perform(post("/system/users/1/delete")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("BIZ_USER_SELF_PROTECTION"));

        mockMvc.perform(post("/system/users/{id}/delete", userId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}
