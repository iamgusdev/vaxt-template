package com.valcub.modules.tag.queries;

import com.valcub.modules.tag.domain.Tag;
import com.valcub.modules.tag.repository.TagRepository;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.PageQuery;
import com.valcub.vaxt.model.PageResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Simple CRUD paginated query slice listing tags ({@code GET /api/tags?page=1&amp;size=20}).
 */
@RestController
public class ListTags {

    private final TagRepository tagRepository;

    public ListTags(TagRepository tagRepository) {
        this.tagRepository = tagRepository;
    }

    @GetMapping("/api/tags")
    public ApiResponse<PageResult<Tag>> handle(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok(tagRepository.findPage(new PageQuery(page, size)));
    }
}
