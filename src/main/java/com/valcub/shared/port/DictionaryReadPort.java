package com.valcub.shared.port;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Callers supply the dictionary codes registered for their authorized business fields. */
public interface DictionaryReadPort {
    record Option(Object value, String label, int sortOrder, boolean enabled) {}
    record Binding(String code, String name, String valueType) {}

    Map<String, List<Option>> options(Collection<String> authorizedCodes);

    List<Binding> bindable(Collection<String> authorizedCodes, String valueType);

    boolean accepts(String code, Object value);
}
