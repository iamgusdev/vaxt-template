package com.valcub.modules.dictionary.queries;

import com.valcub.modules.dictionary.domain.DictionaryType;
import com.valcub.modules.dictionary.domain.DictionaryValues;
import com.valcub.modules.dictionary.repository.DictionaryMapper;
import com.valcub.vaxt.model.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@PreAuthorize("hasAuthority('dictionaries:query')")
public class ListDictionaries {
    public record Item(String id, Object value, String label, int sortOrder, boolean enabled, long revision) {}

    private final DictionaryMapper mapper;

    public ListDictionaries(DictionaryMapper mapper) {
        this.mapper = mapper;
    }

    @GetMapping("/dictionaries")
    public ApiResponse<List<DictionaryType>> types() {
        return ApiResponse.ok(mapper.listTypes());
    }

    @GetMapping("/dictionaries/{code}/items")
    public ApiResponse<List<Item>> items(@PathVariable String code) {
        if (mapper.getType(code) == null) {
            return ApiResponse.fail("BIZ_DICTIONARY_NOT_FOUND", "字典不存在");
        }
        var rows = mapper.listItems(List.of(code)).stream().map(row -> new Item(row.id(),
                DictionaryValues.decode(row.valueType(), row.valueText()), row.label(), row.sortOrder(),
                row.enabled(), row.revision())).toList();
        return ApiResponse.ok(rows);
    }
}
