package com.valcub.modules.position.repository;

import com.valcub.modules.position.domain.model.PositionDetail;
import com.valcub.modules.position.domain.model.PositionGroup;
import com.valcub.modules.position.domain.model.PositionMember;
import com.valcub.vaxt.model.PageQuery;
import com.valcub.vaxt.model.PageResult;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * MyBatis-backed repository for the {@code position} aggregate.
 */
@Repository
public class PositionRepository {

    private final PositionMapper mapper;

    public PositionRepository(PositionMapper mapper) {
        this.mapper = mapper;
    }

    public PageResult<PositionGroup> findPage(String q, String organizationId, PageQuery query) {
        String keyword = q == null ? "" : q.strip();
        String orgFilter = organizationId == null ? "" : organizationId.strip();
        long total = mapper.countByFilter(keyword, orgFilter);
        if (total == 0) {
            return PageResult.empty(query);
        }
        List<PositionGroup> items = mapper.selectPage(keyword, orgFilter, query.offset(), query.size());
        return PageResult.of(items, total, query);
    }

    public List<PositionGroup> findAll() {
        return mapper.selectAll();
    }

    public Optional<PositionGroup> findById(String id) {
        return Optional.ofNullable(mapper.selectById(id));
    }

    public Optional<PositionDetail> findDetailById(String id) {
        PositionGroup group = mapper.selectById(id);
        if (group == null) {
            return Optional.empty();
        }
        Set<String> menuIds = new LinkedHashSet<>(mapper.selectMenuIds(id));
        Set<String> organizationIds = new LinkedHashSet<>(mapper.selectPositionScope(id));
        List<PositionMember> members = mapper.selectMemberUserIds(id).stream()
                .map(userId -> new PositionMember(userId, Set.of()))
                .toList();
        return Optional.of(new PositionDetail(group, menuIds, organizationIds, members));
    }

    public boolean existsByCode(String code, String excludeId) {
        return mapper.countByCode(code, excludeId) > 0;
    }

    @Transactional
    public void saveNew(PositionDetail detail, String actorId, String clientIp) {
        PositionGroup group = detail.group();
        mapper.insertGroup(group.id(), group.code(), group.name(), group.organizationId(), actorId, clientIp);
        replaceAssociations(detail, actorId, clientIp);
    }

    @Transactional
    public void saveUpdate(PositionDetail detail, String actorId, String clientIp) {
        PositionGroup group = detail.group();
        mapper.updateGroup(group.id(), group.code(), group.name(), group.organizationId(), actorId, clientIp);
        replaceAssociations(detail, actorId, clientIp);
    }

    @Transactional
    public void deleteById(String id) {
        mapper.deletePositionScopes(id);
        mapper.deleteGroupMembers(id);
        mapper.deleteGroupMenus(id);
        mapper.deleteGroup(id);
    }

    private void replaceAssociations(PositionDetail detail, String actorId, String clientIp) {
        String groupId = detail.group().id();
        mapper.deleteGroupMenus(groupId);
        for (String menuId : detail.menuIds()) {
            mapper.insertGroupMenu(groupId, menuId, actorId, clientIp);
        }

        mapper.deletePositionScopes(groupId);
        for (String orgId : detail.organizationIds()) {
            mapper.insertPositionScope(groupId, orgId, actorId, clientIp);
        }

        mapper.deleteGroupMembers(groupId);
        for (PositionMember member : detail.members()) {
            mapper.insertGroupMember(groupId, member.userId(), actorId, clientIp);
        }
    }
}
