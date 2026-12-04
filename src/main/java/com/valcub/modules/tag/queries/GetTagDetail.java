package com.valcub.modules.tag.queries;

import com.valcub.modules.tag.domain.Tag;
import com.valcub.modules.tag.domain.TagError;
import com.valcub.modules.tag.repository.TagRepository;
import com.valcub.vaxt.model.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Simple CRUD query slice fetching a single tag by ID ({@code GET /api/tags/{id}}).
 */
@RestController
public class GetTagDetail {

    private final TagRepository tagRepository;

    public GetTagDetail(TagRepository tagRepository) {
        this.tagRepository = tagRepository;
    }

    @GetMapping("/api/tags/{id}")
    public ApiResponse<Tag> handle(@PathVariable long id) {
        return tagRepository.findById(id)
                .map(ApiResponse::ok)
                .orElseGet(() -> ApiResponse.fail(TagError.NOT_FOUND));
    }
}
