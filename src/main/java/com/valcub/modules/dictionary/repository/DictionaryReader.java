package com.valcub.modules.dictionary.repository;

import com.valcub.modules.dictionary.domain.DictionaryType;
import com.valcub.modules.dictionary.domain.DictionaryValues;
import com.valcub.shared.port.DictionaryReadPort;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;

@Service
public class DictionaryReader implements DictionaryReadPort {
    private final DictionaryMapper mapper;

    public DictionaryReader(DictionaryMapper mapper) {
        this.mapper = mapper;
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
