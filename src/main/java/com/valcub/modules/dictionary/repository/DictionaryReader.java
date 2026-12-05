package com.valcub.modules.dictionary.repository;

import com.valcub.modules.dictionary.domain.DictionaryType;
import com.valcub.modules.dictionary.domain.DictionaryValues;
import com.valcub.shared.port.DictionaryReadPort;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class DictionaryReader implements DictionaryReadPort {
    private final DictionaryMapper mapper;

    public DictionaryReader(DictionaryMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Map<String, List<Option>> options(Collection<String> authorizedCodes) {
        if (authorizedCodes.isEmpty()) {
            return Map.of();
        }
        Map<String, List<Option>> result = new LinkedHashMap<>();
        for (String code : authorizedCodes) {
            result.computeIfAbsent(code, ignored -> new ArrayList<>());
        }
        for (var row : mapper.listItems(result.keySet())) {
            result.get(row.code()).add(new Option(DictionaryValues.decode(row.valueType(), row.valueText()),
                    row.label(), row.sortOrder(), row.typeEnabled() && row.enabled()));
        }
        return result;
    }

    @Override
    public List<Binding> bindable(Collection<String> authorizedCodes, String valueType) {
        return authorizedCodes.isEmpty() ? List.of() : mapper.bindable(authorizedCodes, valueType);
    }

    @Override
    public boolean accepts(String code, Object value) {
        DictionaryType type = mapper.getType(code);
        if (type == null || !type.enabled()) {
            return false;
        }
        String encoded = DictionaryValues.encode(type.valueType(), value);
        return encoded != null && mapper.activeValue(code, encoded);
    }
}
