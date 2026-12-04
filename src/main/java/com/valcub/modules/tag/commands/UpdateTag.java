package com.valcub.modules.tag.commands;

import com.valcub.modules.tag.domain.Tag;
import com.valcub.modules.tag.domain.TagError;
import com.valcub.modules.tag.repository.TagRepository;
import com.valcub.vaxt.model.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

/**
 * Simple CRUD command slice updating a tag ({@code PUT /api/tags/{id}}).
 */
@RestController
public class UpdateTag {

    public record Request(@NotBlank String name) {
    }

    private final TagRepository tagRepository;

    public UpdateTag(TagRepository tagRepository) {
        this.tagRepository = tagRepository;
    }

    @PutMapping("/api/tags/{id}")
    public ApiResponse<Tag> handle(@PathVariable long id, @Valid @RequestBody Request request) {
        Optional<Tag> existingOpt = tagRepository.findById(id);
        if (existingOpt.isEmpty()) {
            return ApiResponse.fail(TagError.NOT_FOUND);
        }
        Tag updated = new Tag(id, request.name().trim(), existingOpt.get().createdAt());
        tagRepository.updateName(id, updated.name());
        return ApiResponse.ok(updated);
    }
}
