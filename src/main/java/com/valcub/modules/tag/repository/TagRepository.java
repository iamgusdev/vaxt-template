package com.valcub.modules.tag.repository;

import com.valcub.modules.tag.domain.Tag;
import com.valcub.vaxt.model.PageQuery;
import com.valcub.vaxt.model.PageResult;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * MyBatis-backed repository for the {@code tag} simple CRUD domain.
 */
@Repository
public class TagRepository {

    private final TagMapper tagMapper;

    public TagRepository(TagMapper tagMapper) {
        this.tagMapper = tagMapper;
    }

    public void insert(Tag tag) {
        tagMapper.insert(tag);
    }

    public void updateName(long id, String name) {
        tagMapper.updateName(id, name);
    }

    public Optional<Tag> findById(long id) {
        return Optional.ofNullable(tagMapper.selectById(id));
    }

    public boolean existsByName(String name) {
        return tagMapper.countByName(name) > 0;
    }

    public PageResult<Tag> findPage(PageQuery query) {
        long total = tagMapper.countAll();
        if (total == 0) {
            return PageResult.empty(query);
        }
        List<Tag> items = tagMapper.selectPage(query.offset(), query.size());
        return PageResult.of(items, total, query);
    }

    public boolean deleteById(long id) {
        return tagMapper.deleteById(id) > 0;
    }
}
