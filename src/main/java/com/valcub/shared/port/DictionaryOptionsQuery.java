package com.valcub.shared.port;

import java.util.List;
import java.util.Map;

/** Business-facing dictionary labels, shared by all signed-in clients. */
@FunctionalInterface
public interface DictionaryOptionsQuery {
    record Option(Object value, String label, int sortOrder, boolean enabled) {}

    Map<String, List<Option>> allOptions();
}
