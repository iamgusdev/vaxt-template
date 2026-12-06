package com.valcub.modules.user.slices;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.port.TokenProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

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
    @Transactional
    void genderPreservesTypesAndSupportsOlderClients() throws Exception {
        String bearer = "Bearer " + tokenProvider.createToken(
                new CurrentUser("1", "admin", Set.of("users:create", "users:update", "users:query"), Map.of()));
        ObjectNode create = objectMapper.createObjectNode()
                .put("username", "gender_contract").put("fullName", "性别验收")
                .put("organizationId", "org-root").put("enabled", true).put("password", "Password@123");
        for (String invalid : new String[]{"\"2\"", "false", "2.0", "9", "null"}) {
            create.set("gender", objectMapper.readTree(invalid));
            mockMvc.perform(post("/users").header("Authorization", bearer)
                            .contentType(MediaType.APPLICATION_JSON).content(create.toString()))
                    .andExpect(jsonPath("$.code").value("BIZ_USER_GENDER_INVALID"));
        }
        create.put("gender", 2);
        var result = mockMvc.perform(post("/users").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(create.toString()))
                .andExpect(jsonPath("$.success").value(true)).andReturn();
        String id = objectMapper.readTree(result.getResponse().getContentAsByteArray()).path("data").asText();
        ObjectNode update = objectMapper.createObjectNode().put("fullName", "更新姓名").put("organizationId", "org-root");
        for (int expected : new int[]{2, 1, 0}) {
            var list = mockMvc.perform(get("/users").header("Authorization", bearer).param("q", "gender_contract"))
                    .andReturn();
            long revision = objectMapper.readTree(list.getResponse().getContentAsByteArray())
                    .at("/data/items/0/revision").longValue();
            if (expected != 2) {
                update.put("gender", expected);
            }
            mockMvc.perform(post("/users/{id}", id).header("Authorization", bearer)
                            .param("revision", String.valueOf(revision))
                            .contentType(MediaType.APPLICATION_JSON).content(update.toString()))
                    .andExpect(jsonPath("$.success").value(true));
            mockMvc.perform(get("/users").header("Authorization", bearer).param("q", "gender_contract"))
                    .andExpect(jsonPath("$.data.items[0].gender").value(expected));
        }
    }

    @Test
    void userLifecycleSlicesWorkEndToEnd() throws Exception {
        String token = tokenProvider.createToken(
                new CurrentUser("1", "admin", Set.of("users:query", "users:create", "users:update", "users:delete"), Map.of())
        );

        // 1. Organization tree & options
        mockMvc.perform(get("/users/tree")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].item.id").value("org-root"));

        mockMvc.perform(get("/users/options/organizations/create")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].id").value("org-root"));

        // 2. Create user
        MvcResult createRes = mockMvc.perform(post("/users")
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
        mockMvc.perform(post("/users")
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
        MvcResult listRes = mockMvc.perform(get("/users")
                        .param("q", "alice_slice")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.items[0].username").value("alice_slice"))
                .andExpect(jsonPath("$.data.items[0].gender").value(0))
                .andReturn();

        JsonNode firstItem = objectMapper.readTree(listRes.getResponse().getContentAsString())
                .path("data").path("items").get(0);
        long revision = firstItem.path("revision").asLong();

        // 4. Update user with current revision, then fail on stale revision
        mockMvc.perform(post("/users/{id}", userId)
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

        mockMvc.perform(post("/users/{id}", userId)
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
        mockMvc.perform(post("/users/{id}/status", userId)
                        .param("revision", String.valueOf(revision + 1))
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\": false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(post("/users/1/status")
                        .param("revision", String.valueOf(revision + 2))
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\": false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("BIZ_USER_SELF_PROTECTION"));

        // 6. Change password (mismatch rejected, match accepted)
        mockMvc.perform(post("/users/{id}/password", userId)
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

        mockMvc.perform(post("/users/{id}/password", userId)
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
        mockMvc.perform(post("/users/1/delete")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("BIZ_USER_SELF_PROTECTION"));

        mockMvc.perform(post("/users/{id}/delete", userId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}
