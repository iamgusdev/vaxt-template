package com.valcub.modules.dictionary.domain;

public record DictionaryType(
        String code, String name, String valueType, boolean systemDefined, boolean enabled, long revision
) {}
