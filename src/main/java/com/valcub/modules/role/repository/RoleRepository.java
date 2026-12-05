package com.valcub.modules.role.repository;

import com.valcub.modules.role.domain.model.RoleDetail;
import com.valcub.modules.role.domain.model.RoleGroup;
import com.valcub.modules.role.domain.model.RoleMember;
import com.valcub.shared.kernel.SqlLikeUtils;
import com.valcub.vaxt.model.PageQuery;
import com.valcub.vaxt.model.PageResult;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * MyBatis-backed repository for the {@code role} aggregate.
 */
@Repository
public class RoleRepository {

    private final RoleMapper mapper;

    public RoleRepository(RoleMapper mapper) {
        this.mapper = mapper;
    }

    public PageResult<RoleGroup> findPage(String q, PageQuery query) {
        String keyword = SqlLikeUtils.escape(q);
        long total = mapper.countByKeyword(keyword);
        if (total == 0) {
            return PageResult.empty(query);
        }
        List<RoleGroup> items = mapper.selectPage(keyword, query.offset(), query.size());
        return PageResult.of(items, total, query);
    }

    public Optional<RoleDetail> findDetailById(String id) {
        RoleGroup group = mapper.selectById(id);
        if (group == null) {
            return Optional.empty();
        }
        Set<String> menuIds = new LinkedHashSet<>(mapper.selectMenuIds(id));
        Map<String, Set<String>> memberScopes = new LinkedHashMap<>();
        for (RoleMapper.MemberScopeRow row : mapper.selectMemberRows(id)) {
            Set<String> orgIds = memberScopes.computeIfAbsent(row.userId(), k -> new LinkedHashSet<>());
            if (row.orgId() != null) {
                orgIds.add(row.orgId());
            }
        }
        List<RoleMember> members = memberScopes.entrySet().stream()
                .map(entry -> new RoleMember(entry.getKey(), entry.getValue()))
                .toList();
        return Optional.of(new RoleDetail(group, menuIds, members));
    }

    public boolean existsByCode(String code, String excludeId) {
        return mapper.countByCode(code, excludeId) > 0;
    }

    public void saveNew(RoleDetail detail, String actorId, Instant now, String clientIp) {
        RoleGroup group = detail.group();
        mapper.insertGroup(group.id(), group.code(), group.name(), actorId, now, clientIp);
        insertAssociations(detail, actorId, now, clientIp);
    }

    public boolean saveUpdate(RoleDetail detail, String actorId, Instant now, String clientIp) {
        RoleGroup group = detail.group();
        int updated = mapper.updateGroup(group.id(), group.code(), group.name(), actorId, now, clientIp);
        if (updated != 1) {
            return false;
        }
        String groupId = group.id();
        mapper.deleteGroupMenus(groupId);
        mapper.deleteMemberScopesByGroup(groupId);
        mapper.deleteGroupMembers(groupId);
        insertAssociations(detail, actorId, now, clientIp);
        return true;
    }

    public boolean deleteById(String id) {
        int deleted = mapper.deleteGroup(id);
        if (deleted == 0) {
            return false;
        }
        mapper.deleteMemberScopesByGroup(id);
        mapper.deleteGroupMembers(id);
        mapper.deleteGroupMenus(id);
        return true;
    }

    private void insertAssociations(RoleDetail detail, String actorId, Instant now, String clientIp) {
        String groupId = detail.group().id();
        if (!detail.menuIds().isEmpty()) {
            mapper.insertGroupMenus(groupId, detail.menuIds(), actorId, now, clientIp);
        }

        List<RoleMapper.MemberScopeInsertRow> scopeRows = new ArrayList<>();
        for (RoleMember member : detail.members()) {
            RoleMapper.MemberInsertRow row = new RoleMapper.MemberInsertRow(
                    groupId, member.userId(), actorId, now, clientIp);
            mapper.insertGroupMember(row);
            for (String orgId : member.organizationIds()) {
                scopeRows.add(new RoleMapper.MemberScopeInsertRow(row.getId(), orgId));
            }
        }
        if (!scopeRows.isEmpty()) {
            mapper.insertRoleMemberScopes(scopeRows, actorId, now, clientIp);
        }
    }
}
