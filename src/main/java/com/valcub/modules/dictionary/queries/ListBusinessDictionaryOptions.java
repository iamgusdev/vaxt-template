package com.valcub.modules.dictionary.queries;

import com.valcub.shared.port.DictionaryReadPort;
import com.valcub.shared.port.DictionaryReadPort.Option;
import com.valcub.vaxt.model.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
public class ListBusinessDictionaryOptions {
    private static final Map<String, List<String>> BY_AREA = Map.of(
            "users", List.of("sys.gender", "sys.enabled"),
            "organizations", List.of("sys.enabled"),
            "menus", List.of("sys.menu-kind", "sys.yes-no"),
            "roles", List.of("sys.menu-kind"),
            "positions", List.of("sys.menu-kind")
    );

    private final DictionaryReadPort dictionaries;

    public ListBusinessDictionaryOptions(DictionaryReadPort dictionaries) {
        this.dictionaries = dictionaries;
    }

    @GetMapping("/{area:users|organizations|menus|roles|positions}/dictionary-options")
    @PreAuthorize("hasAnyAuthority(#area + ':query', #area + ':create', #area + ':update')")
    public ApiResponse<Map<String, List<Option>>> options(@PathVariable String area) {
        return ApiResponse.ok(dictionaries.options(BY_AREA.get(area)));
    }
}
