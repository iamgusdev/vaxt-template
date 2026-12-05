package com.valcub.modules.dictionary.commands;

import com.fasterxml.jackson.databind.JsonNode;
import com.valcub.modules.dictionary.domain.DictionaryType;
import com.valcub.modules.dictionary.domain.DictionaryValues;
import com.valcub.modules.dictionary.repository.DictionaryMapper;
import com.valcub.vaxt.kernel.BizException;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.port.IdGenerator;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.security.SecureRandom;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

@RestController
public class ManageDictionaries {
    private static final Pattern CODE = Pattern.compile("[A-Za-z][A-Za-z0-9_.-]{0,63}");
    private static final SecureRandom REVISIONS = new SecureRandom();
    private static final long MAX_SAFE_INTEGER = (1L << 53) - 1;
    private final DictionaryMapper mapper;
    private final IdGenerator ids;
    private final OrganizeDictionaries tree;

    public ManageDictionaries(DictionaryMapper mapper, IdGenerator ids, OrganizeDictionaries tree) {
        this.mapper = mapper;
        this.ids = ids;
        this.tree = tree;
    }

    @PostMapping("/dictionaries")
    @PreAuthorize("hasAuthority('dictionaries:create')")
    @Transactional
    public ApiResponse<Void> createType(@RequestBody JsonNode body) {
        var request = DictionaryRequest.read(body, "code", "name", "valueType", "newItems", "folderName");
        String code = request.text("code", 64);
        if (!CODE.matcher(code).matches() || code.toLowerCase(Locale.ROOT).startsWith("sys.")) {
            throw DictionaryRequest.invalid("code 须以字母开头，由字母、数字、点、下划线或连字符组成；sys. 为保留前缀");
        }
        String type = request.text("valueType", 16);
        if (!DictionaryValues.TYPES.contains(type)) {
            throw DictionaryRequest.invalid("valueType 仅支持 string、integer 或 boolean");
        }
        var dictionary = new DictionaryType(code, request.text("name", 100), type, false, true, nextRevision(0));
        var newItems = newItems(request);
        String folderName = request.nullableText("folderName", 100);
        tree.lock();
        try {
            mapper.createType(dictionary);
        } catch (DuplicateKeyException ex) {
            throw new BizException("BIZ_DICTIONARY_DUPLICATE", "字典编码已存在", ex);
        }
        for (var item : newItems) {
            insertItem(dictionary, true, item);
        }
        tree.placeNew(code, folderName);
        advanceCatalogVersion();
        return ApiResponse.ok();
    }

    @PutMapping("/dictionaries/{code}")
    @PreAuthorize("hasAuthority('dictionaries:update')")
    @Transactional
    public ApiResponse<Void> updateType(@PathVariable String code, @RequestBody JsonNode body) {
        var request = DictionaryRequest.read(body, "name", "enabled", "revision");
        var type = requireType(code);
        boolean enabled = request.enabled();
        updateType(type, request.text("name", 100), enabled, request.revision());
        advanceCatalogVersion();
        return ApiResponse.ok();
    }

    @PutMapping("/dictionaries/{code}/draft")
    @PreAuthorize("""
            hasAnyAuthority('dictionaries:create', 'dictionaries:update', 'dictionaries:delete')
            and (!#body.has('newItems') or hasAuthority('dictionaries:create'))
            and ((!#body.has('info') and !#body.has('updatedItems')) or hasAuthority('dictionaries:update'))
            and (!#body.has('deletedItems') or hasAuthority('dictionaries:delete'))
            """)
    @Transactional
    public ApiResponse<Void> saveDraft(@PathVariable String code, @RequestBody JsonNode body) {
        var request = DictionaryRequest.read(body, "revision", "info", "newItems", "updatedItems", "deletedItems");
        var info = request.optionalObject("info", "name", "enabled");
        var newItems = newItems(request);
        var updatedItems = request.array("updatedItems", "id", "label", "sortOrder", "enabled", "revision");
        var deletedItems = request.array("deletedItems", "id", "revision").stream()
                .map(item -> new DictionaryMapper.ItemRevision(item.text("id", 64), item.revision()))
                .toList();
        if (info == null && newItems.isEmpty() && updatedItems.isEmpty() && deletedItems.isEmpty()) {
            throw DictionaryRequest.invalid("请提交字典信息或字典项的修改");
        }
        var type = requireType(code);
        if (type.systemDefined() && !deletedItems.isEmpty()) {
            throw new BizException("BIZ_DICTIONARY_PROTECTED", "系统字典项不能删除");
        }
        String name = info == null ? type.name() : info.text("name", 100);
        boolean enabled = info == null ? type.enabled() : info.enabled();
        updateType(type, name, enabled, request.revision());
        if (!deletedItems.isEmpty() && mapper.deleteSelectedItems(type.code(), deletedItems) != deletedItems.size()) {
            throw revisionConflict();
        }
        for (var item : newItems) {
            insertItem(type, enabled, item);
        }
        for (var item : updatedItems) {
            updateItem(type, item.text("id", 64), item);
        }
        advanceCatalogVersion();
        return ApiResponse.ok();
    }

    @DeleteMapping("/dictionaries/{code}")
    @PreAuthorize("hasAuthority('dictionaries:delete')")
    @Transactional
    public ApiResponse<Void> deleteType(@PathVariable String code, @RequestParam long revision) {
        tree.lock();
        var type = requireType(code);
        if (type.systemDefined()) {
            throw new BizException("BIZ_DICTIONARY_PROTECTED", "系统字典不能删除");
        }
        if (type.revision() != revision) {
            throw revisionConflict();
        }
        mapper.deleteItems(code);
        checkRevision(mapper.deleteType(code, revision));
        tree.advanceRevision();
        advanceCatalogVersion();
        return ApiResponse.ok();
    }

    @PostMapping("/dictionaries/{code}/items")
    @PreAuthorize("hasAuthority('dictionaries:create')")
    @Transactional
    public ApiResponse<Void> createItem(@PathVariable String code, @RequestBody JsonNode body) {
        var request = DictionaryRequest.read(body, "value", "label", "sortOrder", "revision");
        var type = requireType(code);
        if (body.has("revision") && request.revision() != type.revision()) {
            throw revisionConflict();
        }
        insertItem(type, type.enabled(), request);
        checkRevision(mapper.changeRevision(code, nextRevision(type.revision())));
        advanceCatalogVersion();
        return ApiResponse.ok();
    }

    @PutMapping("/dictionaries/{code}/items/{id}")
    @PreAuthorize("hasAuthority('dictionaries:update')")
    @Transactional
    public ApiResponse<Void> updateItem(@PathVariable String code, @PathVariable String id, @RequestBody JsonNode body) {
        var request = DictionaryRequest.read(body, "label", "sortOrder", "enabled", "revision");
        var type = requireType(code);
        updateItem(type, id, request);
        checkRevision(mapper.changeRevision(code, nextRevision(type.revision())));
        advanceCatalogVersion();
        return ApiResponse.ok();
    }

    private static List<DictionaryRequest> newItems(DictionaryRequest request) {
        return request.array("newItems", "value", "label", "sortOrder", "enabled");
    }

    private void updateType(DictionaryType type, String name, boolean enabled, long revision) {
        if (type.systemDefined() && !enabled) {
            throw protectedDictionary();
        }
        checkRevision(mapper.updateType(type.code(), name, enabled, revision, nextRevision(type.revision())));
    }

    private void insertItem(DictionaryType type, boolean enabled, DictionaryRequest request) {
        if (type.systemDefined()) {
            throw protectedDictionary();
        }
        if (!enabled) {
            throw DictionaryRequest.invalid("字典已停用，请先启用字典");
        }
        String value = DictionaryValues.encode(type.valueType(), request.value());
        if (value == null) {
            throw DictionaryRequest.invalid("value 与字典类型不符、超出支持范围或包含首尾空白");
        }
        int order = request.body().has("sortOrder") ? request.sortOrder() : 0;
        boolean itemEnabled = !request.body().has("enabled") || request.enabled();
        try {
            mapper.createItem(String.valueOf(ids.nextId()), type.code(), value, request.text("label", 100), order, itemEnabled);
        } catch (DuplicateKeyException ex) {
            throw new BizException("BIZ_DICTIONARY_DUPLICATE", "同一字典中的值必须唯一", ex);
        }
    }

    private void updateItem(DictionaryType type, String id, DictionaryRequest request) {
        boolean enabled = request.enabled();
        if (type.systemDefined() && !enabled) {
            throw protectedDictionary();
        }
        checkRevision(mapper.updateItem(type.code(), id, request.text("label", 100), request.sortOrder(),
                enabled, request.revision()));
    }

    private void advanceCatalogVersion() {
        if (mapper.advanceCatalogVersion(UUID.randomUUID().toString()) != 1) {
            throw new IllegalStateException("Dictionary catalog version is missing");
        }
    }

    private DictionaryType requireType(String code) {
        var type = mapper.lockType(code);
        if (type == null) {
            throw new BizException("BIZ_DICTIONARY_NOT_FOUND", "字典不存在");
        }
        return type;
    }

    // A fresh incarnation of the same code also needs a distinct, JSON-safe optimistic lock.
    private static long nextRevision(long current) {
        long next;
        do {
            next = REVISIONS.nextLong(1, MAX_SAFE_INTEGER + 1);
        } while (next == current);
        return next;
    }

    private static BizException protectedDictionary() {
        return new BizException("BIZ_DICTIONARY_PROTECTED", "系统字典的值和启用状态受保护");
    }

    private static BizException revisionConflict() {
        return new BizException("BIZ_DICTIONARY_REVISION_CONFLICT", "字典或选项已变更，请刷新后重试");
    }

    private static void checkRevision(int updated) {
        if (updated != 1) {
            throw revisionConflict();
        }
    }
}
