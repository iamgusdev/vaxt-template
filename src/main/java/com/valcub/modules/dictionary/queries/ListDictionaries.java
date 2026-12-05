package com.valcub.modules.dictionary.queries;

import com.valcub.modules.dictionary.domain.DictionaryType;
import com.valcub.modules.dictionary.domain.DictionaryValues;
import com.valcub.modules.dictionary.repository.DictionaryMapper;
import com.valcub.modules.dictionary.repository.DictionaryTreeMapper;
import com.valcub.modules.dictionary.repository.DictionaryTreeMapper.Folder;
import com.valcub.modules.dictionary.repository.DictionaryTreeMapper.PlacedDictionary;
import com.valcub.vaxt.model.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@PreAuthorize("hasAuthority('dictionaries:query')")
public class ListDictionaries {
    public record Item(String id, Object value, String label, int sortOrder, boolean enabled, long revision) {}

    public record Tree(String revision, List<Folder> folders, List<PlacedDictionary> dictionaries) {}

    private final DictionaryMapper mapper;
    private final DictionaryTreeMapper tree;

    public ListDictionaries(DictionaryMapper mapper, DictionaryTreeMapper tree) {
        this.mapper = mapper;
        this.tree = tree;
    }

    @GetMapping("/dictionaries")
    public ApiResponse<List<DictionaryType>> types() {
        return ApiResponse.ok(mapper.listTypes());
    }

    @GetMapping("/dictionaries/tree")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ApiResponse<Tree> tree() {
        String revision = tree.revision();
        if (revision == null) {
            throw new IllegalStateException("Dictionary tree version is missing");
        }
        return ApiResponse.ok(new Tree(revision, tree.folders(), tree.dictionaries()));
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
