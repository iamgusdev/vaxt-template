package com.valcub.modules.datapage.slices;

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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DataPageSliceTest {

    private static final String VALID_DOC = """
            {
              "formatVersion": "1.0",
              "catalogVersion": "1.0.0",
              "datasetId": "product-categories",
              "datasetRevision": "rev-1",
              "spec": {
                "root": "root",
                "elements": {
                  "root": { "type": "PageShell", "props": { "title": "商品分类" }, "children": ["table"] },
                  "table": {
                    "type": "RecordTable",
                    "props": {
                      "title": "商品分类",
                      "rowKey": "id",
                      "columns": [{ "key": "code", "label": "编码", "type": "string" }, { "key": "name", "label": "名称", "type": "string" }],
                      "allowUpdate": true,
                      "allowDelete": true
                    },
                    "children": []
                  }
                }
              }
            }
            """;

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenProvider tokenProvider;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void fullLifecycleFromDatasetToWorkflowApprovalAndUnbind() throws Exception {
        seedOrgsUsersAndRoles();
        String adminBearer = bearer("1001", "dp_admin", Set.of(
                "data-pages:query", "data-pages:create", "data-pages:update",
                "data-pages:publish", "data-pages:unbind", "menus:delete"
        ));
        String buyerBearer = bearer("1002", "dp_buyer", Set.of("USER"));

        // 1. List & detail dataset (GET only, no path params)
        mockMvc.perform(get("/datasets").header("Authorization", adminBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].datasetId").value("product-categories"));

        mockMvc.perform(get("/datasets/detail").param("datasetId", "product-categories").header("Authorization", adminBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("商品分类"));

        // 2. Create draft idempotently with workflow enabled
        String createBody = """
                {
                  "datasetId": "product-categories",
                  "name": "商品分类审批页",
                  "document": %s,
                  "dataScopePolicy": "MENU_ORG_SCOPE",
                  "workflowEnabled": true,
                  "workflowNodes": [
                    {
                      "nodeCode": "node_purchase",
                      "nodeName": "采购审核",
                      "userIds": [],
                      "roleIds": ["r-purchase"],
                      "positionIds": [],
                      "orgScopeEnabled": true
                    }
                  ],
                  "tags": ["商品"],
                  "idempotencyKey": "idem-create-1"
                }
                """.formatted(VALID_DOC);

        MvcResult createRes1 = mockMvc.perform(post("/data-pages/create")
                        .header("Authorization", adminBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();
        String pageId = readData(createRes1).path("pageId").asText();
        long draftRev = readData(createRes1).path("draftRevision").asLong();

        // Retry with same idempotencyKey returns same pageId
        MvcResult createRes2 = mockMvc.perform(post("/data-pages/create")
                        .header("Authorization", adminBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(pageId, readData(createRes2).path("pageId").asText());

        // 3. Publish and bind to menu
        MvcResult pubRes = mockMvc.perform(post("/data-pages/publish")
                        .header("Authorization", adminBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"pageId":"%s","revision":%d,"bindToMenu":true,"parentMenuId":"0","menuName":"商品分类页","idempotencyKey":"idem-pub-1"}
                                """.formatted(pageId, draftRev)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.mounted").value(true))
                .andReturn();
        String menuId = readData(pubRes).path("menuId").asText();
        long bindingRev = readData(pubRes).path("bindingRevision").asLong();

        // Deleting bound menu is blocked
        mockMvc.perform(post("/menus/" + menuId + "/delete").header("Authorization", adminBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("BIZ_MENU_BOUND_TO_DATA_PAGE"));

        // Unassigned user cannot read published page
        mockMvc.perform(get("/data-pages/published").param("pageId", pageId).header("Authorization", buyerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false));

        // Grant menu to r-purchase (u-buyer has org-sh in r-purchase)
        jdbc.update("""
                INSERT INTO sys_group_menu (group_id, menu_id, create_by, create_time, create_ip)
                VALUES ('r-purchase', ?, 'test', CURRENT_TIMESTAMP(3), '127.0.0.1')
                """, menuId);

        // 4. Create record without orgId auto-binds #{currentUser.orgId} (org-sh); explicit org-bj rejected
        MvcResult recRes = mockMvc.perform(post("/data-pages/records/create")
                        .header("Authorization", buyerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"pageId":"%s","payload":{"code":"BOOK","name":"图书"}}
                                """.formatted(pageId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();
        String rowId = readData(recRes).path("id").asText();
        String savedOrgId = jdbc.queryForObject(
                "SELECT org_id FROM biz_product_category WHERE id = ?", String.class, rowId);
        assertThat(savedOrgId).isEqualTo("org-sh");

        mockMvc.perform(post("/data-pages/records/create")
                        .header("Authorization", buyerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"pageId":"%s","payload":{"code":"ELEC","name":"电子","orgId":"org-bj"}}
                                """.formatted(pageId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false));

        // 5. Submit workflow -> PENDING -> direct update blocked by write-state guard
        mockMvc.perform(post("/data-pages/workflow/submit")
                        .header("Authorization", buyerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"pageId":"%s","rowId":"%s"}
                                """.formatted(pageId, rowId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(post("/data-pages/records/update")
                        .header("Authorization", buyerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"pageId":"%s","rowId":"%s","revision":1,"payload":{"code":"BOOK","name":"篡改","orgId":"org-sh"}}
                                """.formatted(pageId, rowId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false));

        // 6. List tasks & approve -> APPROVED -> history non-empty
        MvcResult tasksRes = mockMvc.perform(get("/data-pages/workflow/tasks")
                        .param("pageId", pageId)
                        .header("Authorization", buyerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].businessId").value(rowId))
                .andReturn();
        long taskId = readData(tasksRes).get(0).path("taskId").asLong();

        mockMvc.perform(post("/data-pages/workflow/approve")
                        .header("Authorization", buyerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"pageId":"%s","taskId":%d,"comment":"同意"}
                                """.formatted(pageId, taskId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.completed").value(true));

        MvcResult histRes = mockMvc.perform(get("/data-pages/workflow/history")
                        .param("pageId", pageId)
                        .param("rowId", rowId)
                        .header("Authorization", buyerBearer))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(readData(histRes).size() >= 1);

        // 7. Unbind menu -> runtime access immediately denied
        mockMvc.perform(post("/data-pages/menu-binding/unbind")
                        .header("Authorization", adminBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"pageId":"%s","menuId":"%s","revision":%d}
                                """.formatted(pageId, menuId, bindingRev)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/data-pages/published").param("pageId", pageId).header("Authorization", buyerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false));
    }

    private void seedOrgsUsersAndRoles() {
        jdbc.update("""
                MERGE INTO sys_org (id, org_name, parent_id, org_level, enabled, create_by, create_time, create_ip)
                KEY(id) VALUES
                ('org-sh', '上海机构', 'org-root', 2, TRUE, 'test', CURRENT_TIMESTAMP(3), '127.0.0.1'),
                ('org-bj', '北京机构', 'org-root', 2, TRUE, 'test', CURRENT_TIMESTAMP(3), '127.0.0.1')
                """);
        jdbc.update("""
                INSERT INTO sys_user (id, username, password, full_name, dept_id, enabled, gender, create_by, create_time, create_ip)
                VALUES
                ('1001', 'dp_admin', 'hash', '配置员', 'org-root', TRUE, 0, 'test', CURRENT_TIMESTAMP(3), '127.0.0.1'),
                ('1002', 'dp_buyer', 'hash', '采购员', 'org-sh', TRUE, 0, 'test', CURRENT_TIMESTAMP(3), '127.0.0.1')
                """);
        jdbc.update("""
                INSERT INTO sys_access_group (id, kind, code, name, create_by, create_time, create_ip)
                VALUES ('r-purchase', 'ROLE', 'DP_PURCHASE', '采购角色', 'test', CURRENT_TIMESTAMP(3), '127.0.0.1')
                """);
        jdbc.update("""
                INSERT INTO sys_group_member (group_id, user_id, create_by, create_time, create_ip)
                VALUES ('r-purchase', '1002', 'test', CURRENT_TIMESTAMP(3), '127.0.0.1')
                """);
        Long memberId = jdbc.queryForObject(
                "SELECT id FROM sys_group_member WHERE group_id = 'r-purchase' AND user_id = '1002'", Long.class);
        jdbc.update("""
                INSERT INTO sys_data_scope (role_member_id, org_id, create_by, create_time, create_ip)
                VALUES (?, 'org-sh', 'test', CURRENT_TIMESTAMP(3), '127.0.0.1')
                """, memberId);
    }

    private String bearer(String userId, String username, Set<String> authorities) {
        return "Bearer " + tokenProvider.createToken(
                new CurrentUser(userId, username, authorities, Map.of()));
    }

    private JsonNode readData(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }
}
