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
import org.springframework.jdbc.core.JdbcTemplate;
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
class PositionSliceTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenProvider tokenProvider;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    @Transactional
    void remoteUserOptionsMatchWholeIdentityAndRespectActionPermissions() throws Exception {
        jdbc.update("""
                INSERT INTO sys_user
                    (id, username, password, full_name, dept_id, enabled, create_by, create_time, create_ip)
                SELECT 'position-search-user', 'second-admin', password, full_name, dept_id,
                       enabled, create_by, create_time, create_ip
                FROM sys_user WHERE id = '1'
                """);

        String auth = "Bearer " + tokenProvider.createToken(
                new CurrentUser(1L, "admin", Set.of("positions:create"), Map.of())
        );
        String path = "/positions/options/users/create";
        mockMvc.perform(get(path).header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
        for (String term : new String[]{" ", "ad", "系统管理", "%", "_"}) {
            mockMvc.perform(get(path).header("Authorization", auth).param("q", term))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data").isEmpty());
        }
        mockMvc.perform(get(path).header("Authorization", auth).param("q", " ADMIN "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].username").value("admin"))
                .andExpect(jsonPath("$.data[0].fullName").value("系统管理员"))
                .andExpect(jsonPath("$.data[0].mobile").doesNotExist());
        mockMvc.perform(get(path).header("Authorization", auth).param("q", "系统管理员"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[1].username").value("second-admin"));
        mockMvc.perform(get("/positions/options/users/update").header("Authorization", auth).param("q", "admin"))
                .andExpect(status().isForbidden());
    }

    @Test
    void positionLifecycleTreeAndOptionsWorkEndToEnd() throws Exception {
        String token = tokenProvider.createToken(
                new CurrentUser(1L, "admin", Set.of("positions:query", "positions:create", "positions:update", "positions:delete"), Map.of())
        );

        mockMvc.perform(get("/positions/options/users/query")
                        .param("q", "admin")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].id").value("1"));

        mockMvc.perform(get("/positions/options/menus/create")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/positions/options/organizations/update")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].id").value("org-root"));

        MvcResult createRes = mockMvc.perform(post("/positions")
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

        mockMvc.perform(get("/positions")
                        .header("Authorization", "Bearer " + token)
                        .param("q", "lead")
                        .param("organizationId", "org-root"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.items[0].id").value(positionId))
                .andExpect(jsonPath("$.data.items[0].organizationId").value("org-root"));

        mockMvc.perform(get("/positions/tree")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].item.id").value("org-root"))
                .andExpect(jsonPath("$.data[0].item.position").value(false))
                .andExpect(jsonPath("$.data[0].children[0].item.id").value(positionId))
                .andExpect(jsonPath("$.data[0].children[0].item.position").value(true));

        MvcResult detailRes = mockMvc.perform(get("/positions/{id}", positionId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.group.id").value(positionId))
                .andExpect(jsonPath("$.data.organizationIds[0]").value("org-root"))
                .andExpect(jsonPath("$.data.members[0].userId").value("1"))
                .andExpect(jsonPath("$.data.members[0].organizationIds").isEmpty())
                .andExpect(jsonPath("$.data.memberUsers.length()").value(1))
                .andExpect(jsonPath("$.data.memberUsers[0].id").value("1"))
                .andExpect(jsonPath("$.data.memberUsers[0].username").value("admin"))
                .andExpect(jsonPath("$.data.memberUsers[0].fullName").value("系统管理员"))
                .andReturn();

        JsonNode detailJson = objectMapper.readTree(detailRes.getResponse().getContentAsString());
        long revision = detailJson.path("data").path("revision").asLong();

        mockMvc.perform(post("/positions/{id}", positionId)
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

        mockMvc.perform(post("/positions/{id}", positionId)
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

        mockMvc.perform(post("/positions/{id}/delete", positionId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value(true));

        mockMvc.perform(get("/positions/{id}", positionId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("BIZ_POSITION_NOT_FOUND"));
    }
}
