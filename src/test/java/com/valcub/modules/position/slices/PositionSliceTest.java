package com.valcub.modules.position.slices;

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
class PositionSliceTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenProvider tokenProvider;

    @Autowired
    ObjectMapper objectMapper;

    @Test
    void positionLifecycleTreeAndOptionsWorkEndToEnd() throws Exception {
        String token = tokenProvider.createToken(
                new CurrentUser(1L, "admin", Set.of("ADMIN"), Map.of())
        );

        mockMvc.perform(get("/system/positions/options/users/query")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].id").value("1"));

        mockMvc.perform(get("/system/positions/options/menus/create")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/system/positions/options/organizations/update")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].id").value("org-root"));

        MvcResult createRes = mockMvc.perform(post("/system/positions")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "pos-tech-lead",
                                  "name": "Tech Lead",
                                  "organizationId": "org-root",
                                  "menuIds": ["system-positions"],
                                  "organizationIds": ["org-root"],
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

        String positionId = objectMapper.readTree(createRes.getResponse().getContentAsString())
                .path("data").asText();

        mockMvc.perform(get("/system/positions")
                        .header("Authorization", "Bearer " + token)
                        .param("q", "lead")
                        .param("organizationId", "org-root"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.items[0].id").value(positionId))
                .andExpect(jsonPath("$.data.items[0].organizationId").value("org-root"));

        mockMvc.perform(get("/system/positions/tree")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].item.id").value("org-root"))
                .andExpect(jsonPath("$.data[0].item.position").value(false))
                .andExpect(jsonPath("$.data[0].children[0].item.id").value(positionId))
                .andExpect(jsonPath("$.data[0].children[0].item.position").value(true));

        MvcResult detailRes = mockMvc.perform(get("/system/positions/{id}", positionId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.group.id").value(positionId))
                .andExpect(jsonPath("$.data.organizationIds[0]").value("org-root"))
                .andExpect(jsonPath("$.data.members[0].userId").value("1"))
                .andExpect(jsonPath("$.data.members[0].organizationIds").isEmpty())
                .andReturn();

        JsonNode detailJson = objectMapper.readTree(detailRes.getResponse().getContentAsString());
        long revision = detailJson.path("data").path("revision").asLong();

        mockMvc.perform(post("/system/positions/{id}", positionId)
                        .header("Authorization", "Bearer " + token)
                        .param("revision", String.valueOf(revision))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "pos-tech-lead-v2",
                                  "name": "Tech Lead V2",
                                  "organizationId": "org-root",
                                  "menuIds": ["system-users"],
                                  "organizationIds": ["org-root"],
                                  "members": [
                                    {
                                      "userId": "1",
                                      "organizationIds": []
                                    }
                                  ]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value(positionId));

        mockMvc.perform(post("/system/positions/{id}", positionId)
                        .header("Authorization", "Bearer " + token)
                        .param("revision", String.valueOf(revision))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "pos-tech-lead-v3",
                                  "name": "Stale Update",
                                  "organizationId": "org-root",
                                  "menuIds": ["system-users"],
                                  "organizationIds": ["org-root"],
                                  "members": []
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("BIZ_POSITION_REVISION_CONFLICT"));

        mockMvc.perform(post("/system/positions/{id}/delete", positionId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value(true));

        mockMvc.perform(get("/system/positions/{id}", positionId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("BIZ_POSITION_NOT_FOUND"));
    }
}
