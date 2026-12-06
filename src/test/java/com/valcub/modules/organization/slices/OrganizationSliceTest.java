package com.valcub.modules.organization.slices;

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
class OrganizationSliceTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenProvider tokenProvider;

    @Autowired
    ObjectMapper objectMapper;

    @Test
    void organizationCrudCascadeUpdateQueriesAndDeleteWorkEndToEnd() throws Exception {
        String token = tokenProvider.createToken(
                new CurrentUser("1", "admin", Set.of("organizations:query", "organizations:create", "organizations:update", "organizations:delete"), Map.of())
        );

        // 1. Create parent org under org-root (level 2) and another sibling org under org-root (level 2)
        MvcResult deptARes = mockMvc.perform(post("/organizations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": "org-root",
                                  "name": "Engineering",
                                  "enabled": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.level").value(2))
                .andReturn();
        String deptAId = objectMapper.readTree(deptARes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        MvcResult deptBRes = mockMvc.perform(post("/organizations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": "org-root",
                                  "name": "Operations",
                                  "enabled": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.level").value(2))
                .andReturn();
        String deptBId = objectMapper.readTree(deptBRes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        // 2. Create child team under Engineering (level 3)
        MvcResult teamRes = mockMvc.perform(post("/organizations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": "%s",
                                  "name": "Platform Team",
                                  "enabled": true
                                }
                                """.formatted(deptAId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.level").value(3))
                .andReturn();
        JsonNode teamJson = objectMapper.readTree(teamRes.getResponse().getContentAsString());
        String teamId = teamJson.path("data").path("id").asText();
        long currentRev = teamJson.path("data").path("revision").asLong();

        // 3. Move Engineering under Operations -> Engineering becomes level 3, Platform Team cascades to level 4
        mockMvc.perform(post("/organizations/{id}", deptAId)
                        .param("revision", String.valueOf(currentRev))
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": "%s",
                                  "name": "Engineering",
                                  "enabled": true
                                }
                                """.formatted(deptBId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.level").value(3));

        // Verify cascaded level on Platform Team via search
        mockMvc.perform(get("/organizations")
                        .param("q", "Platform Team")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.items[0].level").value(4));

        // 4. Tree and options endpoints
        mockMvc.perform(get("/organizations/tree")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].item.id").value("org-root"));

        mockMvc.perform(get("/organizations/options/organizations/query")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // 5. Deleting referenced org-root fails with BIZ_ORG_REFERENCED
        mockMvc.perform(post("/organizations/{id}/delete", "org-root")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("BIZ_ORG_REFERENCED"));

        // 6. Deleting parent with child fails, then deleting leaf-to-root succeeds
        mockMvc.perform(post("/organizations/{id}/delete", deptAId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("BIZ_ORG_HAS_CHILDREN"));

        mockMvc.perform(post("/organizations/{id}/delete", teamId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(post("/organizations/{id}/delete", deptAId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(post("/organizations/{id}/delete", deptBId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void updateOrganizationPreservesDisabledStateWhenEnabledOmitted() throws Exception {
        String token = tokenProvider.createToken(
                new CurrentUser("1", "admin", Set.of("organizations:query", "organizations:create", "organizations:update", "organizations:delete"), Map.of())
        );

        MvcResult createRes = mockMvc.perform(post("/organizations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": "org-root",
                                  "name": "Archived Dept",
                                  "enabled": false
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();
        JsonNode created = objectMapper.readTree(createRes.getResponse().getContentAsString()).path("data");
        String orgId = created.path("id").asText();
        long rev = created.path("revision").asLong();

        try {
            mockMvc.perform(post("/organizations/{id}", orgId)
                            .param("revision", String.valueOf(rev))
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "parentId": "org-root",
                                      "name": "Archived Dept Renamed"
                                    }
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true));

            mockMvc.perform(get("/organizations")
                            .param("q", "Archived Dept Renamed")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.items[0].enabled").value(false));
        } finally {
            mockMvc.perform(post("/organizations/{id}/delete", orgId)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk());
        }
    }
}
