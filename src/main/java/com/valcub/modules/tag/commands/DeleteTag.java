package com.valcub.modules.tag.commands;

import com.valcub.modules.tag.domain.TagError;
import com.valcub.modules.tag.repository.TagRepository;
import com.valcub.vaxt.model.ApiResponse;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Simple CRUD command slice deleting a tag ({@code DELETE /api/tags/{id}}).
 */
@RestController
public class DeleteTag {

    private final TagRepository tagRepository;

    public DeleteTag(TagRepository tagRepository) {
        this.tagRepository = tagRepository;
    }

    @DeleteMapping("/api/tags/{id}")
    public ApiResponse<Void> handle(@PathVariable long id) {
        if (!tagRepository.deleteById(id)) {
            return ApiResponse.fail(TagError.NOT_FOUND);
        }
        return ApiResponse.ok();
    }
}
