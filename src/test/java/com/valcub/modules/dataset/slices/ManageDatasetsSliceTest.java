package com.valcub.modules.dataset.slices;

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
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ManageDatasetsSliceTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenProvider tokenProvider;

    @Autowired
    ObjectMapper objectMapper;

    @Test
    void tableIntrospectionAndDatasetCrudLifecycle() throws Exception {
        String bearer = bearer("u-admin", Set.of(
                "datasets:query", "datasets:create", "datasets:update", "datasets:delete",
                "data-pages:query"
        ));

        // 1. List available tables
        MvcResult tablesRes = mockMvc.perform(get("/datasets/tables").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andReturn();
        JsonNode tablesData = objectMapper.readTree(tablesRes.getResponse().getContentAsString()).path("data");
        assertThat(tablesData.isArray()).isTrue();
        assertThat(tablesData.size()).isGreaterThan(0);

        // 2. Inspect columns of a real table (biz_product_category exists in test-schema.sql)
        MvcResult colsRes = mockMvc.perform(get("/datasets/table-columns")
                        .param("tableName", "BIZ_PRODUCT_CATEGORY")
                        .header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andReturn();
        JsonNode colsData = objectMapper.readTree(colsRes.getResponse().getContentAsString()).path("data");
        assertThat(colsData.isArray()).isTrue();
        assertThat(colsData.size()).isGreaterThan(0);

        // 3. Create a custom table-backed dataset
        Map<String, Object> createBody = Map.of(
                "datasetId", "custom-categories",
                "name", "自定义商品分类",
                "sourceType", "TABLE",
                "tableName", "BIZ_PRODUCT_CATEGORY",
                "rowKey", "id",
                "orgField", "org_id",
                "creatorField", "creator_id",
                "capabilities", Map.of("query", true, "create", true, "update", true, "delete", true),
                "fields", List.of(
                        Map.of(
                                "key", "code",
                                "label", "分类编码",
                                "type", "string",
                                "queryable", true,
                                "listable", true,
                                "creatable", true,
                                "updatable", true,
                                "required", true,
                                "hiddenInForm", false
                        ),
                        Map.of(
                                "key", "name",
                                "label", "分类名称",
                                "type", "string",
                                "queryable", true,
                                "listable", true,
                                "creatable", true,
                                "updatable", true,
                                "required", true,
                                "hiddenInForm", false
                        )
                )
        );
        MvcResult createRes = mockMvc.perform(post("/datasets/create")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.datasetId").value("custom-categories"))
                .andExpect(jsonPath("$.data.builtIn").value(false))
                .andReturn();
        long revision = objectMapper.readTree(createRes.getResponse().getContentAsString())
                .path("data").path("revision").asLong();
        assertThat(revision).isGreaterThan(0);

        // 4. Verify it appears in both /datasets/manage and /datasets (used by data-pages)
        mockMvc.perform(get("/datasets/manage").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.datasetId=='custom-categories')].name").value("自定义商品分类"));

        mockMvc.perform(get("/datasets").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.datasetId=='custom-categories')].name").value("自定义商品分类"));

        // 5. Update the dataset
        Map<String, Object> updateBody = Map.of(
                "datasetId", "custom-categories",
                "name", "自定义商品分类V2",
                "sourceType", "TABLE",
                "tableName", "BIZ_PRODUCT_CATEGORY",
                "rowKey", "id",
                "orgField", "org_id",
                "creatorField", "creator_id",
                "capabilities", Map.of("query", true, "create", true, "update", true, "delete", false),
                "fields", createBody.get("fields"),
                "revision", revision
        );
        mockMvc.perform(post("/datasets/update")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.name").value("自定义商品分类V2"));

        // 6. Delete the custom dataset
        mockMvc.perform(post("/datasets/delete")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("datasetId", "custom-categories"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data").value(true));
    }

    private String bearer(String username, Set<String> authorities) {
        CurrentUser user = new CurrentUser("1", username, authorities, Map.of());
        return "Bearer " + tokenProvider.createToken(user);
    }
}
