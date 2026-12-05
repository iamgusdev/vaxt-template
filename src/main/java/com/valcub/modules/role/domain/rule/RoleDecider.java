package com.valcub.modules.role.domain.rule;

import com.valcub.modules.role.domain.error.RoleError;
import com.valcub.modules.role.domain.event.RoleEvent;
import com.valcub.modules.role.domain.model.RoleDetail;
import com.valcub.modules.role.domain.model.RoleGroup;
import com.valcub.modules.role.domain.model.RoleMember;
import com.valcub.vaxt.kernel.CommandOutcome;
import com.valcub.vaxt.kernel.Result;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Pure functional decider governing role creation, updates, and deletion.
 * Zero Spring, IO, or persistence dependencies.
 */
public final class RoleDecider {

    private RoleDecider() {
    }

    public static Result<CommandOutcome<RoleDetail, RoleEvent>, RoleError> create(
            String id,
            String code,
            String name,
            Set<String> menuIds,
            List<RoleMember> members,
            boolean codeExists,
            boolean menusExist,
            boolean usersExist,
            boolean organizationsExist,
            Instant now
    ) {
        return validate(id, code, name, menuIds, members, codeExists, menusExist, usersExist, organizationsExist)
                .map(detail -> CommandOutcome.of(
                        detail,
                        new RoleEvent.RoleCreated(id, detail.group().code(), detail.group().name(), now)
                ));
    }

    public static Result<CommandOutcome<RoleDetail, RoleEvent>, RoleError> update(
            RoleDetail current,
            String code,
            String name,
            Set<String> menuIds,
            List<RoleMember> members,
            boolean codeExists,
            boolean menusExist,
            boolean usersExist,
            boolean organizationsExist,
            Instant now
    ) {
        if (current == null || current.group() == null) {
            return Result.err(RoleError.NOT_FOUND);
        }
        String id = current.group().id();
        return validate(id, code, name, menuIds, members, codeExists, menusExist, usersExist, organizationsExist)
                .map(detail -> CommandOutcome.of(
                        detail,
                        new RoleEvent.RoleUpdated(id, detail.group().code(), detail.group().name(), now)
                ));
    }

    public static Result<CommandOutcome<RoleGroup, RoleEvent>, RoleError> delete(
            RoleGroup current,
            Instant now
    ) {
        if (current == null) {
            return Result.err(RoleError.NOT_FOUND);
        }
        return Result.ok(CommandOutcome.of(current, new RoleEvent.RoleDeleted(current.id(), now)));
    }

    public static Set<String> extractMenuIds(Set<String> menuIds) {
        if (menuIds == null) {
            return Set.of();
        }
        return menuIds.stream()
                .filter(id -> id != null && !id.isBlank())
                .map(String::trim)
                .collect(Collectors.toSet());
    }

    public static Set<String> extractUserIds(List<RoleMember> members) {
        if (members == null) {
            return Set.of();
        }
        return members.stream()
                .filter(member -> member != null)
                .map(RoleMember::userId)
                .filter(id -> id != null && !id.isBlank())
                .map(String::trim)
                .collect(Collectors.toSet());
    }

    public static Set<String> extractOrganizationIds(List<RoleMember> members) {
        if (members == null) {
            return Set.of();
        }
        return members.stream()
                .filter(member -> member != null)
                .flatMap(member -> member.organizationIds().stream())
                .filter(id -> id != null && !id.isBlank())
                .map(String::trim)
                .collect(Collectors.toSet());
    }

    private static Result<RoleDetail, RoleError> validate(
            String id,
            String code,
            String name,
            Set<String> menuIds,
            List<RoleMember> members,
            boolean codeExists,
            boolean menusExist,
            boolean usersExist,
            boolean organizationsExist
    ) {
        if (code == null || code.isBlank()) {
            return Result.err(RoleError.INVALID_CODE);
        }
        if (name == null || name.isBlank()) {
            return Result.err(RoleError.INVALID_NAME);
        }
        if (codeExists) {
            return Result.err(RoleError.CODE_EXISTS);
        }

        if (menuIds != null) {
            for (String menuId : menuIds) {
                if (menuId == null || menuId.isBlank()) {
                    return Result.err(RoleError.MENU_NOT_FOUND);
                }
            }
        }

        List<RoleMember> safeMembers = members == null ? List.of() : members;
        Set<String> seenUsers = new HashSet<>();
        for (RoleMember member : safeMembers) {
            if (member == null) {
                return Result.err(RoleError.DUPLICATE_MEMBER);
            }
            String userId = member.userId() == null ? "" : member.userId().trim();
            if (userId.isEmpty() || !seenUsers.add(userId)) {
                return Result.err(RoleError.DUPLICATE_MEMBER);
            }
            if (member.organizationIds().isEmpty()) {
                return Result.err(RoleError.EMPTY_MEMBER_SCOPE);
            }
            for (String orgId : member.organizationIds()) {
                if (orgId == null || orgId.isBlank()) {
                    return Result.err(RoleError.ORGANIZATION_NOT_FOUND);
                }
            }
        }

        if (!menusExist) {
            return Result.err(RoleError.MENU_NOT_FOUND);
        }
        if (!usersExist) {
            return Result.err(RoleError.USER_NOT_FOUND);
        }
        if (!organizationsExist) {
            return Result.err(RoleError.ORGANIZATION_NOT_FOUND);
        }

        List<RoleMember> normalizedMembers = safeMembers.stream()
                .map(m -> new RoleMember(
                        m.userId().trim(),
                        m.organizationIds().stream().map(String::trim).collect(Collectors.toSet())
                ))
                .toList();

        Set<String> normalizedMenus = menuIds == null
                ? Set.of()
                : menuIds.stream().map(String::trim).collect(Collectors.toSet());

        RoleGroup group = new RoleGroup(id, code.trim(), name.trim());
        return Result.ok(new RoleDetail(group, normalizedMenus, normalizedMembers));
    }
}
