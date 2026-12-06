package com.valcub.modules.role.slices;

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
class RoleSliceTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenProvider tokenProvider;

    @Autowired
    ObjectMapper objectMapper;

    @Test
    void roleLifecycleAndOptionsWorkEndToEnd() throws Exception {
        String token = tokenProvider.createToken(
                new CurrentUser("1", "admin", Set.of("roles:query", "roles:create", "roles:update", "roles:delete", "positions:query", "positions:delete"), Map.of())
        );

        mockMvc.perform(get("/roles/options/users/query")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].id").value("1"));

        mockMvc.perform(get("/roles/options/menus/create")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/roles/options/organizations/update")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].id").value("org-root"));

        MvcResult createRes = mockMvc.perform(post("/roles")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "role-auditor",
                                  "name": "System Auditor",
                                  "menuIds": ["system-roles"],
                                  "members": [
                                    {
                                      "userId": "1",
                                      "organizationIds": ["org-root"]
                                    }
                                  ]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();

        String roleId = objectMapper.readTree(createRes.getResponse().getContentAsString())
                .path("data").asText();

        mockMvc.perform(get("/roles")
                        .header("Authorization", "Bearer " + token)
                        .param("q", "auditor"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.items[0].id").value(roleId))
                .andExpect(jsonPath("$.data.items[0].code").value("role-auditor"));

        MvcResult detailRes = mockMvc.perform(get("/roles/{id}", roleId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.group.id").value(roleId))
                .andExpect(jsonPath("$.data.menuIds[0]").value("system-roles"))
                .andExpect(jsonPath("$.data.members[0].userId").value("1"))
                .andExpect(jsonPath("$.data.members[0].organizationIds[0]").value("org-root"))
                .andReturn();

        JsonNode detailJson = objectMapper.readTree(detailRes.getResponse().getContentAsString());
        long revision = detailJson.path("data").path("revision").asLong();

        mockMvc.perform(post("/roles/{id}", roleId)
                        .header("Authorization", "Bearer " + token)
                        .param("revision", String.valueOf(revision))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "role-auditor-v2",
                                  "name": "System Auditor V2",
                                  "menuIds": ["system-users"],
                                  "members": [
                                    {
                                      "userId": "1",
                                      "organizationIds": ["org-root"]
                                    }
                                  ]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value(roleId));

        mockMvc.perform(post("/roles/{id}", roleId)
                        .header("Authorization", "Bearer " + token)
                        .param("revision", String.valueOf(revision))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "role-auditor-v3",
                                  "name": "Stale Update",
                                  "menuIds": ["system-users"],
                                  "members": [
                                    {
                                      "userId": "1",
                                      "organizationIds": ["org-root"]
                                    }
                                  ]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("BIZ_ROLE_REVISION_CONFLICT"));

        mockMvc.perform(post("/roles/{id}/delete", roleId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value(true));

        mockMvc.perform(get("/roles/{id}", roleId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("BIZ_ROLE_NOT_FOUND"));
    }

    @Test
    void roleAndPositionEndpointsIsolateAccessGroupsByKind() throws Exception {
        String token = tokenProvider.createToken(
                new CurrentUser("1", "admin", Set.of("roles:query", "roles:create", "roles:update", "roles:delete", "positions:query", "positions:delete"), Map.of())
        );

        MvcResult createRoleRes = mockMvc.perform(post("/roles")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "role-kind-iso",
                                  "name": "Kind Isolation Role",
                                  "menuIds": ["system-roles"],
                                  "members": []
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();
        String roleId = objectMapper.readTree(createRoleRes.getResponse().getContentAsString())
                .path("data").asText();

        try {
            mockMvc.perform(get("/positions/{id}", roleId)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.code").value("BIZ_POSITION_NOT_FOUND"));

            mockMvc.perform(post("/positions/{id}/delete", roleId)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.code").value("BIZ_POSITION_NOT_FOUND"));
        } finally {
            mockMvc.perform(post("/roles/{id}/delete", roleId)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk());
        }
    }
}
