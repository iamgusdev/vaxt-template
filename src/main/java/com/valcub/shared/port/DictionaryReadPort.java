package com.valcub.shared.port;

import java.util.Collection;
import java.util.List;

/** Field binding and write-side validation for typed dictionary values. */
public interface DictionaryReadPort {
    record Binding(String code, String name, String valueType) {}

    List<Binding> bindable(Collection<String> authorizedCodes, String valueType);

    boolean accepts(String code, Object value);
}
