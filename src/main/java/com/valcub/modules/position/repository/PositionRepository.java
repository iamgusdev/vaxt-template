package com.valcub.modules.position.repository;

import com.valcub.modules.position.domain.model.PositionDetail;
import com.valcub.modules.position.domain.model.PositionGroup;
import com.valcub.modules.position.domain.model.PositionMember;
import com.valcub.shared.kernel.SqlLikeUtils;
import com.valcub.vaxt.model.PageQuery;
import com.valcub.vaxt.model.PageResult;
import org.springframework.stereotype.Repository;

import java.time.Instant;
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
        String keyword = SqlLikeUtils.escape(q);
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

    public void saveNew(PositionDetail detail, String actorId, Instant now, String clientIp) {
        PositionGroup group = detail.group();
        mapper.insertGroup(group.id(), group.code(), group.name(), group.organizationId(), actorId, now, clientIp);
        insertAssociations(detail, actorId, now, clientIp);
    }

    public boolean saveUpdate(PositionDetail detail, String actorId, Instant now, String clientIp) {
        PositionGroup group = detail.group();
        int updated = mapper.updateGroup(
                group.id(), group.code(), group.name(), group.organizationId(), actorId, now, clientIp);
        if (updated != 1) {
            return false;
        }
        String groupId = group.id();
        mapper.deleteGroupMenus(groupId);
        mapper.deletePositionScopes(groupId);
        mapper.deleteGroupMembers(groupId);
        insertAssociations(detail, actorId, now, clientIp);
        return true;
    }

    public boolean deleteById(String id) {
        int deleted = mapper.deleteGroup(id);
        if (deleted == 0) {
            return false;
        }
        mapper.deletePositionScopes(id);
        mapper.deleteGroupMembers(id);
        mapper.deleteGroupMenus(id);
        return true;
    }

    private void insertAssociations(PositionDetail detail, String actorId, Instant now, String clientIp) {
        String groupId = detail.group().id();
        if (!detail.menuIds().isEmpty()) {
            mapper.insertGroupMenus(groupId, detail.menuIds(), actorId, now, clientIp);
        }
        if (!detail.organizationIds().isEmpty()) {
            mapper.insertPositionScopes(groupId, detail.organizationIds(), actorId, now, clientIp);
        }
        if (!detail.members().isEmpty()) {
            List<String> userIds = detail.members().stream()
                    .map(PositionMember::userId)
                    .toList();
            mapper.insertGroupMembers(groupId, userIds, actorId, now, clientIp);
        }
    }
}
