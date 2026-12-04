package com.valcub.modules.menu.slices;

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
class MenuSliceTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenProvider tokenProvider;

    @Autowired
    ObjectMapper objectMapper;

    @Test
    void menuCrudTreeReorderOptionsAndDeleteWorkEndToEnd() throws Exception {
        String token = tokenProvider.createToken(
                new CurrentUser(1L, "admin", Set.of("ADMIN"), Map.of())
        );

        // 1. Create a PAGE menu under 'system'
        MvcResult createPageRes = mockMvc.perform(post("/system/menus")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": "system",
                                  "name": "Audit Logs",
                                  "kind": "PAGE",
                                  "path": "/system/audit-logs",
                                  "icon": "file-text"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();

        JsonNode pageJson = objectMapper.readTree(createPageRes.getResponse().getContentAsString());
        String pageId = pageJson.path("data").path("id").asText();
        long rev1 = pageJson.path("data").path("revision").asLong();

        // 2. Create two BUTTON menus under the new page
        MvcResult btn1Res = mockMvc.perform(post("/system/menus")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": "%s",
                                  "name": "Export Audit",
                                  "kind": "BUTTON",
                                  "permission": "system:audit:export"
                                }
                                """.formatted(pageId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();
        String btn1Id = objectMapper.readTree(btn1Res.getResponse().getContentAsString())
                .path("data").path("id").asText();

        MvcResult btn2Res = mockMvc.perform(post("/system/menus")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": "%s",
                                  "name": "Purge Audit",
                                  "kind": "BUTTON",
                                  "permission": "system:audit:purge"
                                }
                                """.formatted(pageId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();
        JsonNode btn2Json = objectMapper.readTree(btn2Res.getResponse().getContentAsString());
        String btn2Id = btn2Json.path("data").path("id").asText();
        long revAfterBtns = btn2Json.path("data").path("revision").asLong();

        // 3. Stale revision update fails with BIZ_MENU_REVISION_CONFLICT
        mockMvc.perform(post("/system/menus/{id}", pageId)
                        .param("revision", String.valueOf(rev1))
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": "system",
                                  "name": "Audit Logs Updated",
                                  "kind": "PAGE",
                                  "path": "/system/audit-logs"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("BIZ_MENU_REVISION_CONFLICT"));

        // 4. Current revision update succeeds
        MvcResult updateRes = mockMvc.perform(post("/system/menus/{id}", pageId)
                        .param("revision", String.valueOf(revAfterBtns))
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": "system",
                                  "name": "Audit Logs Updated",
                                  "kind": "PAGE",
                                  "path": "/system/audit-logs"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();
        long revAfterUpdate = objectMapper.readTree(updateRes.getResponse().getContentAsString())
                .path("data").path("revision").asLong();

        // 5. Reorder buttons
        mockMvc.perform(post("/system/menus/order")
                        .param("revision", String.valueOf(revAfterUpdate))
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": "%s",
                                  "ids": ["%s", "%s"]
                                }
                                """.formatted(pageId, btn2Id, btn1Id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // 6. Query endpoints: search, tree, options
        mockMvc.perform(get("/system/menus")
                        .param("q", "Audit Logs Updated")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.items[0].name").value("Audit Logs Updated"));

        mockMvc.perform(get("/system/menus/tree")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].item.id").value("system"));

        mockMvc.perform(get("/system/menus/options/menus/create")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // 7. Delete page before children fails, then delete children and page succeeds
        mockMvc.perform(post("/system/menus/{id}/delete", pageId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("BIZ_MENU_HAS_CHILDREN"));

        mockMvc.perform(post("/system/menus/{id}/delete", btn1Id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(post("/system/menus/{id}/delete", btn2Id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(post("/system/menus/{id}/delete", pageId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}
