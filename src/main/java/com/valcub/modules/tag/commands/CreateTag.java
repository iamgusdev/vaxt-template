package com.valcub.modules.tag.commands;

import com.valcub.modules.tag.domain.Tag;
import com.valcub.modules.tag.domain.TagError;
import com.valcub.modules.tag.repository.TagRepository;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.port.ClockProvider;
import com.valcub.vaxt.port.IdGenerator;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Simple CRUD command slice creating a tag ({@code POST /api/tags}).
 */
@RestController
public class CreateTag {

    public record Request(@NotBlank String name) {
    }

    private final IdGenerator idGenerator;
    private final ClockProvider clockProvider;
    private final TagRepository tagRepository;

    public CreateTag(IdGenerator idGenerator, ClockProvider clockProvider, TagRepository tagRepository) {
        this.idGenerator = idGenerator;
        this.clockProvider = clockProvider;
        this.tagRepository = tagRepository;
    }

    @PostMapping("/api/tags")
    public ApiResponse<Tag> handle(@Valid @RequestBody Request request) {
        String trimmed = request.name().trim();
        if (tagRepository.existsByName(trimmed)) {
            return ApiResponse.fail(TagError.DUPLICATE_NAME);
        }
        Tag tag = new Tag(idGenerator.nextId(), trimmed, clockProvider.now());
        tagRepository.insert(tag);
        return ApiResponse.ok(tag);
    }
}
