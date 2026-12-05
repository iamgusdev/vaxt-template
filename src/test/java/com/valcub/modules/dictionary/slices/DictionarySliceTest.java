package com.valcub.modules.dictionary.slices;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.valcub.modules.dictionary.repository.DictionaryMapper;
import com.valcub.shared.port.DictionaryReadPort;
import com.valcub.shared.port.DictionaryOptionsQuery;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.port.TokenProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class DictionarySliceTest {
    private static final String CATALOG = "/dictionaries";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired TokenProvider tokens;
    @Autowired DictionaryMapper mapper;
    @Autowired DictionaryReadPort dictionaries;
    @Autowired DictionaryOptionsQuery publicOptions;

    @Test
    void manageTypedValuesAndPreserveHistory() throws Exception {
        String admin = token("dictionaries:create", "dictionaries:query", "dictionaries:update");
        String code = "delivery.stage";
        String items = CATALOG + "/" + code + "/items";
        var create = Map.of("code", code, "name", "交付状态", "valueType", "integer");
        assertSuccess(post(CATALOG), admin, create);
        assertFailure(post(CATALOG), admin, create, "BIZ_DICTIONARY_DUPLICATE");
        assertFailure(post(items), admin, Map.of("value", "0", "label", "未开始"), "REQ_INVALID_PARAM");
        assertFailure(post(items), admin, Map.of("value", 9_007_199_254_740_992L, "label", "无法无损提交"), "REQ_INVALID_PARAM");
        assertSuccess(post(items), admin, Map.of("value", 0, "label", "未开始"));
        assertFailure(post(items), admin, Map.of("value", 0, "label", "重复"), "BIZ_DICTIONARY_DUPLICATE");
        var row = response(get(items), admin, null).path("data").get(0);
        String id = row.path("id").asText();
        assertThat(row.path("value").isIntegralNumber()).isTrue();
        assertThat(dictionaries.accepts(code, 0)).isTrue();
        assertThat(dictionaries.accepts(code, "0")).isFalse();
        assertThat(dictionaries.bindable(List.of(code, "sys.enabled"), "integer"))
                .extracting(DictionaryReadPort.Binding::code).containsExactly(code);

        var rename = Map.of("label", "待交付", "sortOrder", 2, "enabled", true, "revision", 0);
        assertSuccess(put(items + "/" + id), admin, rename);
        assertFailure(put(items + "/" + id), admin, rename, "BIZ_DICTIONARY_REVISION_CONFLICT");
        assertFailure(put(CATALOG + "/sys.gender/items/" + id), admin, rename, "BIZ_DICTIONARY_REVISION_CONFLICT");
        assertFailure(put(items + "/" + id), admin, Map.of("value", 2, "label", "偷偷改值",
                "sortOrder", 2, "enabled", true, "revision", 1), "REQ_INVALID_PARAM");
        assertSuccess(put(items + "/" + id), admin, Map.of("label", "待交付", "sortOrder", 2, "enabled", false, "revision", 1));
        assertThat(dictionaries.accepts(code, 0)).isFalse();
        assertThat(publicOptions.allOptions().get(code))
                .containsExactly(new DictionaryOptionsQuery.Option(0L, "待交付", 2, false));

        assertSuccess(put(items + "/" + id), admin, Map.of("label", "待交付", "sortOrder", 2, "enabled", true, "revision", 2));
        assertSuccess(put(CATALOG + "/" + code), admin, Map.of("name", "已停用的字典", "enabled", false, "revision", typeRevision(code, admin)));
        assertThat(dictionaries.accepts(code, 0)).isFalse();
        assertThat(publicOptions.allOptions().get(code).getFirst().enabled()).isFalse();
        assertThat(dictionaries.bindable(List.of(code), "integer")).isEmpty();
    }

    @Test
    void createDictionaryWithInitialItemsOrRollBackAllOfIt() throws Exception {
        String creator = token("dictionaries:create", "dictionaries:query");
        String code = "delivery.aggregate-create";
        String path = CATALOG + "/" + code;
        var no = Map.of("value", false, "label", "未完成", "sortOrder", 1);
        var yes = Map.of("value", true, "label", "已完成", "sortOrder", 2);
        String previousVersion = mapper.catalogVersion();
        assertFailure(post(CATALOG), creator, Map.of("code", code, "name", "完成状态", "valueType", "boolean",
                "newItems", List.of(no, no)), "BIZ_DICTIONARY_DUPLICATE");
        assertFailure(get(path + "/items"), creator, null, "BIZ_DICTIONARY_NOT_FOUND");
        assertThat(mapper.catalogVersion()).isEqualTo(previousVersion);
        assertThat(publicOptions.allOptions()).doesNotContainKey(code);

        assertSuccess(post(CATALOG), creator, Map.of("code", code, "name", "完成状态", "valueType", "boolean",
                "newItems", List.of(no, yes)));
        assertThat(mapper.catalogVersion()).isNotEqualTo(previousVersion);
        assertThat(publicOptions.allOptions().get(code)).containsExactly(
                new DictionaryOptionsQuery.Option(false, "未完成", 1, true),
                new DictionaryOptionsQuery.Option(true, "已完成", 2, true));
    }

    @Test
    void saveDictionaryAndItemsTogetherAndKeepStateOnStaleVersions() throws Exception {
        String admin = token("dictionaries:create", "dictionaries:update", "dictionaries:query");
        String code = "delivery.aggregate-edit";
        String path = CATALOG + "/" + code;
        assertSuccess(post(CATALOG), admin, Map.of("code", code, "name", "起始名称", "valueType", "integer",
                "newItems", List.of(Map.of("value", 0, "label", "待处理"))));
        var original = response(get(path + "/items"), admin, null).path("data").get(0);
        long revision = typeRevision(code, admin);
        long itemRevision = original.path("revision").asLong();
        String id = original.path("id").asText();
        var info = Map.of("name", "更新后的名称", "enabled", true);
        var additions = List.of(Map.of("value", 1, "label", "进行中", "sortOrder", 2));
        var changed = Map.of("id", id, "label", "草稿", "sortOrder", 1, "enabled", false, "revision", itemRevision);
        var stale = Map.of("id", id, "label", "草稿", "sortOrder", 1, "enabled", false, "revision", itemRevision + 1);
        String previousVersion = mapper.catalogVersion();

        assertFailure(put(path + "/draft"), admin, Map.of("revision", revision, "info", info,
                "newItems", additions, "updatedItems", List.of(stale)), "BIZ_DICTIONARY_REVISION_CONFLICT");
        assertThat(mapper.getType(code).name()).isEqualTo("起始名称");
        assertThat(typeRevision(code, admin)).isEqualTo(revision);
        assertThat(mapper.catalogVersion()).isEqualTo(previousVersion);
        assertThat(response(get(path + "/items"), admin, null).path("data")).containsExactly(original);

        var draft = Map.of("revision", revision, "info", info, "newItems", additions, "updatedItems", List.of(changed));
        assertSuccess(put(path + "/draft"), admin, draft);
        assertThat(mapper.getType(code).name()).isEqualTo("更新后的名称");
        assertThat(typeRevision(code, admin)).isNotEqualTo(revision);
        assertThat(publicOptions.allOptions().get(code)).containsExactly(
                new DictionaryOptionsQuery.Option(0L, "草稿", 1, false),
                new DictionaryOptionsQuery.Option(1L, "进行中", 2, true));
        assertFailure(put(path + "/draft"), admin, draft, "BIZ_DICTIONARY_REVISION_CONFLICT");
    }

    @Test
    void draftChecksEachWritePermissionAndProtectsSystemValues() throws Exception {
        String creator = token("dictionaries:create", "dictionaries:query");
        String editor = token("dictionaries:update", "dictionaries:query");
        String admin = token("dictionaries:create", "dictionaries:update", "dictionaries:query");
        String code = "delivery.aggregate-permissions";
        String path = CATALOG + "/" + code + "/draft";
        assertSuccess(post(CATALOG), creator, Map.of("code", code, "name", "待维护", "valueType", "string"));
        long revision = typeRevision(code, creator);
        var add = List.of(Map.of("value", "a", "label", "甲"));
        var info = Map.of("name", "已维护", "enabled", true);
        assertForbidden(put(path), creator, Map.of("revision", revision, "info", info, "newItems", add));
        assertForbidden(put(path), editor, Map.of("revision", revision, "newItems", add));
        assertSuccess(put(path), creator, Map.of("revision", revision, "newItems", add));
        assertSuccess(put(path), editor, Map.of("revision", typeRevision(code, editor), "info", info));
        assertThat(mapper.getType(code).name()).isEqualTo("已维护");

        String system = CATALOG + "/sys.enabled/draft";
        long systemRevision = typeRevision("sys.enabled", admin);
        assertFailure(put(system), admin, Map.of("revision", systemRevision, "newItems", List.of(Map.of(
                "value", false, "label", "扩充"))), "BIZ_DICTIONARY_PROTECTED");
        assertFailure(put(system), admin, Map.of("revision", systemRevision, "updatedItems", List.of(Map.of(
                "id", "sys.enabled.false", "label", "停用", "sortOrder", 1, "enabled", false, "revision", 0))),
                "BIZ_DICTIONARY_PROTECTED");
    }

    @Test
    void authenticatedUsersCanReadAllOptionsButCannotManageSystemTypes() throws Exception {
        String users = token();
        mvc.perform(get(CATALOG)).andExpect(status().isUnauthorized());
        mvc.perform(get(CATALOG).header("Authorization", users)).andExpect(status().isForbidden());
        mvc.perform(get("/dictionary-options")).andExpect(status().isUnauthorized());
        mvc.perform(post(CATALOG).header("Authorization", token("dictionaries:query"))
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        String admin = token("dictionaries:create", "dictionaries:query", "dictionaries:update");
        assertSuccess(get(CATALOG), admin, null);
        assertFailure(post(CATALOG), admin, Map.of("code","sys.fake","name","系统","valueType","string"), "REQ_INVALID_PARAM");
        assertFailure(post(CATALOG + "/sys.gender/items"), admin, Map.of("value", 3, "label", "额外值"), "BIZ_DICTIONARY_PROTECTED");
        assertFailure(put(CATALOG + "/sys.enabled"), admin, Map.of("name", "状态", "enabled", false, "revision", 0), "BIZ_DICTIONARY_PROTECTED");
        assertFailure(put(CATALOG + "/sys.enabled/items/sys.enabled.false"), admin, Map.of("label", "停用", "sortOrder", 1,
                "enabled", false, "revision", 0), "BIZ_DICTIONARY_PROTECTED");

        var projection = response(get("/dictionary-options"), users, null).path("data");
        assertThat(projection.has("sys.menu-kind")).isTrue();
        assertThat(projection.path("sys.gender").get(0).path("value").isIntegralNumber()).isTrue();
        var disabled = projection.path("sys.enabled").get(1);
        assertThat(disabled.path("value").isBoolean()).isTrue();
        assertThat(disabled.path("value").booleanValue()).isFalse();
        assertThat(disabled.has("revision")).isFalse();
        assertThat(disabled.has("id")).isFalse();
    }

    @Test
    void concurrentCreationCannotReplaceAnExistingItem() throws Exception {
        String admin = token("dictionaries:create", "dictionaries:query");
        String code = "test.concurrent-items";
        String items = CATALOG + "/" + code + "/items";
        assertSuccess(post(CATALOG), admin, Map.of("code", code, "name", "并发写入", "valueType", "boolean"));
        Callable<JsonNode> insert = () -> response(post(items), admin, Map.of("value", false, "label", "否"));
        try (var executor = Executors.newFixedThreadPool(2)) {
            var calls = executor.invokeAll(List.of(insert, insert));
            assertThat(List.of(calls.get(0).get().path("code").asText(), calls.get(1).get().path("code").asText()))
                    .containsExactlyInAnyOrder("OK", "BIZ_DICTIONARY_DUPLICATE");
        }
        assertThat(response(get(items), admin, null).path("data").size()).isOne();
        assertThat(dictionaries.accepts(code, false)).isTrue();
        assertThat(dictionaries.accepts(code, "false")).isFalse();
    }

    @Test
    void deleteRequiresItsOwnPermissionAndProtectsSystemTypes() throws Exception {
        String path = CATALOG + "/sys.gender";
        String admin = token("dictionaries:delete", "dictionaries:query");
        String revision = Long.toString(typeRevision("sys.gender", admin));
        mvc.perform(delete(path).param("revision", revision)).andExpect(status().isUnauthorized());
        mvc.perform(delete(path).param("revision", revision).header("Authorization",
                        token("dictionaries:query", "dictionaries:update", "dictionaries:create")))
                .andExpect(status().isForbidden());
        assertFailure(delete(path).param("revision", revision), admin, null, "BIZ_DICTIONARY_PROTECTED");
        assertThat(response(get(path + "/items"), admin, null).path("data").size()).isEqualTo(3);
    }

    @Test
    void staleDeleteKeepsChangedItemsAndCannotDeleteARecreatedDictionary() throws Exception {
        String admin = token("dictionaries:create", "dictionaries:query", "dictionaries:update", "dictionaries:delete");
        String code = "delivery.temp";
        String path = CATALOG + "/" + code;
        String items = path + "/items";
        var type = Map.of("code", code, "name", "临时状态", "valueType", "string");
        assertSuccess(post(CATALOG), admin, type);
        long emptyRevision = typeRevision(code, admin);
        assertSuccess(post(items), admin, Map.of("value", "draft", "label", "草稿"));
        assertFailure(delete(path).param("revision", Long.toString(emptyRevision)), admin, null,
                "BIZ_DICTIONARY_REVISION_CONFLICT");

        var item = response(get(items), admin, null).path("data").get(0);
        long beforeEdit = typeRevision(code, admin);
        assertSuccess(put(items + "/" + item.path("id").asText()), admin,
                Map.of("label", "新草稿", "sortOrder", 1, "enabled", true, "revision", item.path("revision").asLong()));
        assertFailure(delete(path).param("revision", Long.toString(beforeEdit)), admin, null,
                "BIZ_DICTIONARY_REVISION_CONFLICT");
        assertThat(response(get(items), admin, null).path("data").get(0).path("label").asText()).isEqualTo("新草稿");

        long confirmed = typeRevision(code, admin);
        assertSuccess(delete(path).param("revision", Long.toString(confirmed)), admin, null);
        assertFailure(get(items), admin, null, "BIZ_DICTIONARY_NOT_FOUND");
        assertThat(dictionaries.bindable(List.of(code), "string")).isEmpty();
        assertSuccess(post(CATALOG), admin, type);
        assertFailure(delete(path).param("revision", Long.toString(confirmed)), admin, null,
                "BIZ_DICTIONARY_REVISION_CONFLICT");
        assertFailure(post(items), admin, Map.of("value", "old", "label", "旧草稿", "revision", confirmed),
                "BIZ_DICTIONARY_REVISION_CONFLICT");
        assertThat(response(get(items), admin, null).path("data").size()).isZero();
        assertSuccess(delete(path).param("revision", Long.toString(typeRevision(code, admin))), admin, null);
    }

    @Test
    void concurrentDeleteAndAddHaveOneCommittedOutcome() throws Exception {
        String admin = token("dictionaries:create", "dictionaries:query", "dictionaries:delete");
        String code = "test.concurrent-delete";
        String path = CATALOG + "/" + code;
        assertSuccess(post(CATALOG), admin, Map.of("code", code, "name", "同时新增与删除", "valueType", "boolean"));
        String revision = Long.toString(typeRevision(code, admin));
        Callable<JsonNode> remove = () -> response(delete(path).param("revision", revision), admin, null);
        Callable<JsonNode> add = () -> response(post(path + "/items"), admin, Map.of("value", false, "label", "否"));
        try (var executor = Executors.newFixedThreadPool(2)) {
            var calls = executor.invokeAll(List.of(remove, add));
            String removeResult = calls.get(0).get().path("code").asText();
            String addResult = calls.get(1).get().path("code").asText();
            if ("OK".equals(removeResult)) {
                assertThat(addResult).isEqualTo("BIZ_DICTIONARY_NOT_FOUND");
                assertFailure(get(path + "/items"), admin, null, "BIZ_DICTIONARY_NOT_FOUND");
            } else {
                assertThat(removeResult).isEqualTo("BIZ_DICTIONARY_REVISION_CONFLICT");
                assertThat(addResult).isEqualTo("OK");
                assertThat(dictionaries.accepts(code, false)).isTrue();
            }
        }
    }

    private long typeRevision(String code, String user) throws Exception {
        for (var row : response(get(CATALOG), user, null).path("data")) {
            if (code.equals(row.path("code").asText())) {
                return row.path("revision").longValue();
            }
        }
        throw new AssertionError("Missing dictionary " + code);
    }

    private String token(String... permissions) {
        return "Bearer " + tokens.createToken(new CurrentUser(1L, "admin", Set.of(permissions), Map.of()));
    }

    private JsonNode response(MockHttpServletRequestBuilder request, String token, Object body) throws Exception {
        request.header("Authorization", token);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body));
        }
        var result = mvc.perform(request).andExpect(status().isOk()).andReturn();
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    private void assertForbidden(MockHttpServletRequestBuilder request, String user, Object body) throws Exception {
        mvc.perform(request.header("Authorization", user).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(body))).andExpect(status().isForbidden());
    }

    private void assertSuccess(MockHttpServletRequestBuilder request, String token, Object body) throws Exception {
        var result = response(request, token, body);
        assertThat(result.path("success").asBoolean()).as(result.toString()).isTrue();
    }

    private void assertFailure(MockHttpServletRequestBuilder request, String token, Object body, String code) throws Exception {
        var result = response(request, token, body);
        assertThat(result.path("success").asBoolean()).isFalse();
        assertThat(result.path("code").asText()).isEqualTo(code);
    }
}
