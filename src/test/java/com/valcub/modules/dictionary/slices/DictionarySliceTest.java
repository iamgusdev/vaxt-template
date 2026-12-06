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
        var no = Map.of("value", false, "label", "未完成", "sortOrder", 1, "enabled", false);
        var yes = Map.of("value", true, "label", "已完成", "sortOrder", 2);
        String previousVersion = mapper.catalogVersion();
        assertFailure(post(CATALOG), creator, Map.of("code", code, "name", "完成状态", "valueType", "boolean",
                "newItems", List.of(no, no)), "BIZ_DICTIONARY_DUPLICATE");
        assertFailure(post(CATALOG), creator, Map.of("code", code, "name", "完成状态", "valueType", "boolean",
                "newItems", List.of(Map.of("value", false, "label", "未完成", "enabled", "false"))), "REQ_INVALID_PARAM");
        assertFailure(get(path + "/items"), creator, null, "BIZ_DICTIONARY_NOT_FOUND");
        assertThat(mapper.catalogVersion()).isEqualTo(previousVersion);
        assertThat(publicOptions.allOptions()).doesNotContainKey(code);

        assertSuccess(post(CATALOG), creator, Map.of("code", code, "name", "完成状态", "valueType", "boolean",
                "newItems", List.of(no, yes)));
        assertThat(mapper.catalogVersion()).isNotEqualTo(previousVersion);
        assertThat(publicOptions.allOptions().get(code)).containsExactly(
                new DictionaryOptionsQuery.Option(false, "未完成", 1, false),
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
        String deleter = token("dictionaries:delete");
        String admin = token("dictionaries:create", "dictionaries:update", "dictionaries:query");
        String code = "delivery.aggregate-permissions";
        String typePath = CATALOG + "/" + code;
        String path = typePath + "/draft";
        assertSuccess(post(CATALOG), creator, Map.of("code", code, "name", "待维护", "valueType", "string"));
        long revision = typeRevision(code, creator);
        var add = List.of(Map.of("value", "a", "label", "甲"));
        var info = Map.of("name", "已维护", "enabled", true);
        assertForbidden(put(path), creator, Map.of("revision", revision, "info", info, "newItems", add));
        assertForbidden(put(path), editor, Map.of("revision", revision, "newItems", add));
        assertSuccess(put(path), creator, Map.of("revision", revision, "newItems", add));
        assertSuccess(put(path), editor, Map.of("revision", typeRevision(code, editor), "info", info));
        assertThat(mapper.getType(code).name()).isEqualTo("已维护");
        long currentRevision = typeRevision(code, editor);
        var item = response(get(typePath + "/items"), editor, null).path("data").get(0);
        var removed = List.of(itemRevision(item));
        var deletion = Map.of("revision", currentRevision, "deletedItems", removed);
        mvc.perform(put(path).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(deletion)))
                .andExpect(status().isUnauthorized());
        assertForbidden(put(path), editor, deletion);
        assertForbidden(put(path), deleter, Map.of("revision", currentRevision, "info", info, "deletedItems", removed));
        assertForbidden(put(path), deleter, Map.of("revision", currentRevision, "newItems", add, "deletedItems", removed));
        assertSuccess(put(path), deleter, deletion);
        assertThat(publicOptions.allOptions().get(code)).isEmpty();

        String system = CATALOG + "/sys.enabled/draft";
        long systemRevision = typeRevision("sys.enabled", admin);
        assertFailure(put(system), admin, Map.of("revision", systemRevision, "newItems", List.of(Map.of(
                "value", false, "label", "扩充"))), "BIZ_DICTIONARY_PROTECTED");
        assertFailure(put(system), admin, Map.of("revision", systemRevision, "updatedItems", List.of(Map.of(
                "id", "sys.enabled.false", "label", "停用", "sortOrder", 1, "enabled", false, "revision", 0))),
                "BIZ_DICTIONARY_PROTECTED");
        assertFailure(put(system), deleter, Map.of("revision", systemRevision, "deletedItems", List.of(Map.of(
                "id", "sys.enabled.false", "revision", 0))), "BIZ_DICTIONARY_PROTECTED");
        assertThat(dictionaries.accepts("sys.enabled", false)).isTrue();
    }

    @Test
    void deleteItemsWithOtherDraftChangesOrRollBackAllOfThem() throws Exception {
        String admin = token("dictionaries:create", "dictionaries:update", "dictionaries:delete", "dictionaries:query");
        String code = "delivery.aggregate-item-delete";
        String path = CATALOG + "/" + code;
        String itemsPath = path + "/items";
        String draftPath = path + "/draft";
        assertSuccess(post(CATALOG), admin, Map.of("code", code, "name", "原名称", "valueType", "string",
                "newItems", List.of(Map.of("value", "a", "label", "甲", "sortOrder", 1),
                        Map.of("value", "b", "label", "乙", "sortOrder", 2),
                        Map.of("value", "c", "label", "丙", "sortOrder", 3))));
        var original = response(get(itemsPath), admin, null).path("data");
        var first = itemRevision(original.get(0));
        var second = itemRevision(original.get(1));
        var third = original.get(2);
        long revision = typeRevision(code, admin);
        String previousVersion = mapper.catalogVersion();
        var info = Map.of("name", "新名称", "enabled", true);
        var additions = List.of(Map.of("value", "a", "label", "替换甲", "sortOrder", 1, "enabled", false));
        var update = Map.of("id", third.path("id").asText(), "label", "更新丙", "sortOrder", 2, "enabled", true,
                "revision", third.path("revision").asLong());
        var staleSecond = Map.of("id", original.get(1).path("id").asText(), "revision", 1);
        assertFailure(put(draftPath), admin, Map.of("revision", revision, "info", info, "newItems", additions,
                "updatedItems", List.of(update), "deletedItems", List.of(first, staleSecond)),
                "BIZ_DICTIONARY_REVISION_CONFLICT");
        assertFailure(put(draftPath), admin, Map.of("revision", revision, "deletedItems", List.of(first, first)),
                "BIZ_DICTIONARY_REVISION_CONFLICT");
        assertFailure(put(draftPath), admin, Map.of("revision", revision, "deletedItems", List.of(first),
                "newItems", List.of(Map.of("value", "b", "label", "重复乙"))), "BIZ_DICTIONARY_DUPLICATE");
        assertThat(mapper.getType(code).name()).isEqualTo("原名称");
        assertThat(typeRevision(code, admin)).isEqualTo(revision);
        assertThat(mapper.catalogVersion()).isEqualTo(previousVersion);
        assertThat(response(get(itemsPath), admin, null).path("data")).isEqualTo(original);

        assertSuccess(put(draftPath), admin, Map.of("revision", revision, "info", info, "newItems", additions,
                "updatedItems", List.of(update), "deletedItems", List.of(first, second)));
        assertThat(mapper.getType(code).name()).isEqualTo("新名称");
        assertThat(mapper.catalogVersion()).isNotEqualTo(previousVersion);
        var after = response(get(itemsPath), admin, null).path("data");
        assertThat(after.get(0).path("id").asText()).isNotEqualTo(original.get(0).path("id").asText());
        assertThat(publicOptions.allOptions().get(code)).containsExactly(
                new DictionaryOptionsQuery.Option("a", "替换甲", 1, false),
                new DictionaryOptionsQuery.Option("c", "更新丙", 2, true));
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

    @Test
    void groupsDictionariesAndReusesFolderNamesWithinTheCreateTransaction() throws Exception {
        String admin = token("dictionaries:query", "dictionaries:create");
        String tree = CATALOG + "/tree";
        assertForbidden(get(tree), token(), null);
        assertSuccess(post(CATALOG), admin, Map.of("code", "tree.root", "name", "根字典", "valueType", "string"));
        String revision = tree(admin).path("revision").asText();
        assertFailure(post(CATALOG), admin, Map.of("code", "tree.invalid", "name", "无效字典", "valueType", "boolean",
                "folderName", "回滚目录", "newItems", List.of(Map.of("value", "true", "label", "错误值"))),
                "REQ_INVALID_PARAM");
        var afterFailure = tree(admin);
        assertThat(afterFailure.path("revision").asText()).isEqualTo(revision);
        assertThat(found(afterFailure.path("folders"), "name", "回滚目录")).isNull();
        assertThat(found(afterFailure.path("dictionaries"), "code", "tree.invalid")).isNull();

        assertSuccess(post(CATALOG), admin, Map.of("code", "tree.alpha", "name", "甲字典", "valueType", "string",
                "folderName", "采购"));
        assertSuccess(post(CATALOG), admin, Map.of("code", "tree.beta", "name", "乙字典", "valueType", "string",
                "folderName", " 采购 "));
        var snapshot = tree(admin);
        String folderId = found(snapshot.path("folders"), "name", "采购").path("id").asText();
        var dictionaries = snapshot.path("dictionaries");
        assertThat(found(dictionaries, "code", "tree.root").path("folderId").isNull()).isTrue();
        assertThat(found(dictionaries, "code", "tree.alpha").path("folderId").asText()).isEqualTo(folderId);
        assertThat(found(dictionaries, "code", "tree.beta").path("folderId").asText()).isEqualTo(folderId);
        assertThat(found(dictionaries, "code", "sys.gender").path("folderId").isNull()).isTrue();
    }

    @Test
    void ordersRootAndFolderChildrenWithVersionChecksAndDeletesOnlyEmptyFolders() throws Exception {
        String admin = token("dictionaries:query", "dictionaries:create", "dictionaries:update", "dictionaries:delete");
        String reader = token("dictionaries:query");
        assertSuccess(post(CATALOG), admin, Map.of("code", "tree.move.one", "name", "甲", "valueType", "string",
                "folderName", "排序采购"));
        assertSuccess(post(CATALOG), admin, Map.of("code", "tree.move.two", "name", "乙", "valueType", "string",
                "folderName", "排序库存"));
        var original = tree(admin);
        String source = found(original.path("folders"), "name", "排序采购").path("id").asText();
        String destination = found(original.path("folders"), "name", "排序库存").path("id").asText();
        String revision = original.path("revision").asText();
        String order = CATALOG + "/tree/order";
        String remove = CATALOG + "/folders/" + source;
        var originalOptions = publicOptions.allOptions();
        var wrongDepth = move(revision, "folder:" + source, destination, null);
        assertFailure(put(order), admin, wrongDepth, "REQ_INVALID_PARAM");
        assertFailure(delete(remove).param("revision", revision), admin, null, "BIZ_DICTIONARY_FOLDER_NOT_EMPTY");
        var putBefore = move(revision, "dictionary:tree.move.one", destination, "dictionary:tree.move.two");
        assertForbidden(put(order), reader, putBefore);
        assertSuccess(put(order), admin, putBefore);
        assertFailure(put(order), admin, putBefore, "BIZ_DICTIONARY_TREE_REVISION_CONFLICT");
        var moved = tree(admin);
        var one = found(moved.path("dictionaries"), "code", "tree.move.one");
        var two = found(moved.path("dictionaries"), "code", "tree.move.two");
        assertThat(one.path("folderId").asText()).isEqualTo(destination);
        assertThat(one.path("sortOrder").asInt()).isLessThan(two.path("sortOrder").asInt());

        revision = moved.path("revision").asText();
        assertSuccess(put(order), admin, move(revision, "folder:" + destination, null, "folder:" + source));
        var reordered = tree(admin);
        assertThat(found(reordered.path("folders"), "id", destination).path("sortOrder").asInt())
                .isLessThan(found(reordered.path("folders"), "id", source).path("sortOrder").asInt());

        revision = reordered.path("revision").asText();
        assertSuccess(put(order), admin, move(revision, "dictionary:tree.move.one", null, "folder:" + destination));
        var root = tree(admin);
        assertThat(found(root.path("dictionaries"), "code", "tree.move.one").path("folderId").isNull()).isTrue();
        assertThat(found(root.path("folders"), "id", source)).isNotNull();
        revision = root.path("revision").asText();
        mvc.perform(delete(remove).param("revision", revision).header("Authorization", reader))
                .andExpect(status().isForbidden());
        assertSuccess(delete(remove).param("revision", revision), admin, null);
        assertThat(found(tree(admin).path("folders"), "id", source)).isNull();
        assertThat(publicOptions.allOptions()).isEqualTo(originalOptions);
    }

    private JsonNode tree(String user) throws Exception {
        return response(get(CATALOG + "/tree"), user, null).path("data");
    }

    private JsonNode move(String revision, String nodeKey, String parentId, String beforeKey) {
        return json.createObjectNode().put("revision", revision).put("nodeKey", nodeKey)
                .put("parentId", parentId).put("beforeKey", beforeKey);
    }

    private static JsonNode found(JsonNode rows, String field, String value) {
        for (var row : rows) {
            if (value.equals(row.path(field).asText())) {
                return row;
            }
        }
        return null;
    }

    private static Map<String, Object> itemRevision(JsonNode item) {
        return Map.of("id", item.path("id").asText(), "revision", item.path("revision").asLong());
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
        return "Bearer " + tokens.createToken(new CurrentUser("1", "admin", Set.of(permissions), Map.of()));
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
