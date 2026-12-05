package com.valcub.shared.queries;

import com.valcub.shared.port.DictionaryOptionsQuery;
import com.valcub.shared.port.DictionaryOptionsQuery.Option;
import com.valcub.vaxt.model.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
public class GetDictionaryOptions {
    private final DictionaryOptionsQuery query;

    public GetDictionaryOptions(DictionaryOptionsQuery query) {
        this.query = query;
    }

    @GetMapping("/dictionary-options")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Map<String, List<Option>>> options() {
        return ApiResponse.ok(query.allOptions());
    }
}
