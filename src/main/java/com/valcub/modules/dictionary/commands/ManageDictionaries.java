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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;
import java.util.regex.Pattern;

@RestController
public class ManageDictionaries {
    private static final Pattern CODE = Pattern.compile("[A-Za-z][A-Za-z0-9_.-]{0,63}");
    private final DictionaryMapper mapper;
    private final IdGenerator ids;

    public ManageDictionaries(DictionaryMapper mapper, IdGenerator ids) {
        this.mapper = mapper;
        this.ids = ids;
    }

    @PostMapping("/dictionaries")
    @PreAuthorize("hasAuthority('dictionaries:create')")
    public ApiResponse<Void> createType(@RequestBody JsonNode body) {
        var request = DictionaryRequest.read(body, "code", "name", "valueType");
        String code = request.text("code", 64);
        if (!CODE.matcher(code).matches() || code.toLowerCase(Locale.ROOT).startsWith("sys.")) {
            throw DictionaryRequest.invalid("code 须以字母开头，由字母、数字、点、下划线或连字符组成；sys. 为保留前缀");
        }
        String type = request.text("valueType", 16);
        if (!DictionaryValues.TYPES.contains(type)) {
            throw DictionaryRequest.invalid("valueType 仅支持 string、integer 或 boolean");
        }
        var dictionary = new DictionaryType(code, request.text("name", 100), type, false, true, 0);
        try {
            mapper.createType(dictionary);
        } catch (DuplicateKeyException ex) {
            throw new BizException("BIZ_DICTIONARY_DUPLICATE", "字典编码已存在", ex);
        }
        return ApiResponse.ok();
    }

    @PutMapping("/dictionaries/{code}")
    @PreAuthorize("hasAuthority('dictionaries:update')")
    @Transactional
    public ApiResponse<Void> updateType(@PathVariable String code, @RequestBody JsonNode body) {
        var request = DictionaryRequest.read(body, "name", "enabled", "revision");
        var type = requireType(code);
        boolean enabled = request.enabled();
        if (type.systemDefined() && !enabled) {
            throw protectedDictionary();
        }
        checkRevision(mapper.updateType(code, request.text("name", 100), enabled, request.revision()));
        return ApiResponse.ok();
    }

    @PostMapping("/dictionaries/{code}/items")
    @PreAuthorize("hasAuthority('dictionaries:create')")
    @Transactional
    public ApiResponse<Void> createItem(@PathVariable String code, @RequestBody JsonNode body) {
        var request = DictionaryRequest.read(body, "value", "label", "sortOrder");
        var type = requireType(code);
        if (type.systemDefined()) {
            throw protectedDictionary();
        }
        if (!type.enabled()) {
            throw DictionaryRequest.invalid("字典已停用，请先启用字典");
        }
        String value = DictionaryValues.encode(type.valueType(), request.value());
        if (value == null) {
            throw DictionaryRequest.invalid("value 与字典类型不符、超出支持范围或包含首尾空白");
        }
        int order = body.has("sortOrder") ? request.sortOrder() : 0;
        try {
            mapper.createItem(String.valueOf(ids.nextId()), code, value, request.text("label", 100), order);
        } catch (DuplicateKeyException ex) {
            throw new BizException("BIZ_DICTIONARY_DUPLICATE", "同一字典中的值必须唯一", ex);
        }
        return ApiResponse.ok();
    }

    @PutMapping("/dictionaries/{code}/items/{id}")
    @PreAuthorize("hasAuthority('dictionaries:update')")
    @Transactional
    public ApiResponse<Void> updateItem(@PathVariable String code, @PathVariable String id, @RequestBody JsonNode body) {
        var request = DictionaryRequest.read(body, "label", "sortOrder", "enabled", "revision");
        var type = requireType(code);
        boolean enabled = request.enabled();
        if (type.systemDefined() && !enabled) {
            throw protectedDictionary();
        }
        checkRevision(mapper.updateItem(code, id, request.text("label", 100), request.sortOrder(),
                enabled, request.revision()));
        return ApiResponse.ok();
    }

    private DictionaryType requireType(String code) {
        var type = mapper.lockType(code);
        if (type == null) {
            throw new BizException("BIZ_DICTIONARY_NOT_FOUND", "字典不存在");
        }
        return type;
    }

    private static BizException protectedDictionary() {
        return new BizException("BIZ_DICTIONARY_PROTECTED", "系统字典的值和启用状态受保护");
    }

    private static void checkRevision(int updated) {
        if (updated != 1) {
            throw new BizException("BIZ_DICTIONARY_REVISION_CONFLICT", "字典或选项已变更，请刷新后重试");
        }
    }
}
