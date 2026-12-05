package com.valcub.modules.position.domain.rule;

import com.valcub.modules.position.domain.error.PositionError;
import com.valcub.modules.position.domain.event.PositionEvent;
import com.valcub.modules.position.domain.model.PositionDetail;
import com.valcub.modules.position.domain.model.PositionGroup;
import com.valcub.modules.position.domain.model.PositionMember;
import com.valcub.vaxt.kernel.CommandOutcome;
import com.valcub.vaxt.kernel.Result;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Pure functional decider governing position creation, updates, and deletion.
 * Zero Spring, IO, or persistence dependencies.
 */
public final class PositionDecider {

    private PositionDecider() {
    }

    public static Result<CommandOutcome<PositionDetail, PositionEvent>, PositionError> create(
            String id,
            String code,
            String name,
            String organizationId,
            Set<String> menuIds,
            Set<String> positionScope,
            List<PositionMember> members,
            boolean codeExists,
            boolean menusExist,
            boolean usersExist,
            boolean organizationsExist,
            Instant now
    ) {
        return validate(id, code, name, organizationId, menuIds, positionScope, members,
                codeExists, menusExist, usersExist, organizationsExist)
                .map(detail -> CommandOutcome.of(
                        detail,
                        new PositionEvent.PositionCreated(
                                id,
                                detail.group().code(),
                                detail.group().name(),
                                detail.group().organizationId(),
                                now
                        )
                ));
    }

    public static Result<CommandOutcome<PositionDetail, PositionEvent>, PositionError> update(
            PositionDetail current,
            String code,
            String name,
            String organizationId,
            Set<String> menuIds,
            Set<String> positionScope,
            List<PositionMember> members,
            boolean codeExists,
            boolean menusExist,
            boolean usersExist,
            boolean organizationsExist,
            Instant now
    ) {
        if (current == null || current.group() == null) {
            return Result.err(PositionError.NOT_FOUND);
        }
        String id = current.group().id();
        return validate(id, code, name, organizationId, menuIds, positionScope, members,
                codeExists, menusExist, usersExist, organizationsExist)
                .map(detail -> CommandOutcome.of(
                        detail,
                        new PositionEvent.PositionUpdated(
                                id,
                                detail.group().code(),
                                detail.group().name(),
                                detail.group().organizationId(),
                                now
                        )
                ));
    }

    public static Result<CommandOutcome<PositionGroup, PositionEvent>, PositionError> delete(
            PositionGroup current,
            Instant now
    ) {
        if (current == null) {
            return Result.err(PositionError.NOT_FOUND);
        }
        return Result.ok(CommandOutcome.of(current, new PositionEvent.PositionDeleted(current.id(), now)));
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

    public static Set<String> extractUserIds(List<PositionMember> members) {
        if (members == null) {
            return Set.of();
        }
        return members.stream()
                .filter(member -> member != null)
                .map(PositionMember::userId)
                .filter(id -> id != null && !id.isBlank())
                .map(String::trim)
                .collect(Collectors.toSet());
    }

    public static Set<String> referencedOrganizations(String organizationId, Set<String> positionScope) {
        Set<String> orgs = new HashSet<>();
        if (organizationId != null && !organizationId.isBlank()) {
            orgs.add(organizationId.trim());
        }
        if (positionScope != null) {
            positionScope.stream()
                    .filter(id -> id != null && !id.isBlank())
                    .map(String::trim)
                    .forEach(orgs::add);
        }
        return orgs;
    }

    private static Result<PositionDetail, PositionError> validate(
            String id,
            String code,
            String name,
            String organizationId,
            Set<String> menuIds,
            Set<String> positionScope,
            List<PositionMember> members,
            boolean codeExists,
            boolean menusExist,
            boolean usersExist,
            boolean organizationsExist
    ) {
        if (code == null || code.isBlank()) {
            return Result.err(PositionError.INVALID_CODE);
        }
        if (name == null || name.isBlank()) {
            return Result.err(PositionError.INVALID_NAME);
        }
        if (organizationId == null || organizationId.isBlank()) {
            return Result.err(PositionError.ORGANIZATION_REQUIRED);
        }
        if (positionScope == null || positionScope.isEmpty()) {
            return Result.err(PositionError.EMPTY_POSITION_SCOPE);
        }
        for (String orgId : positionScope) {
            if (orgId == null || orgId.isBlank()) {
                return Result.err(PositionError.ORGANIZATION_NOT_FOUND);
            }
        }
        if (menuIds != null) {
            for (String menuId : menuIds) {
                if (menuId == null || menuId.isBlank()) {
                    return Result.err(PositionError.MENU_NOT_FOUND);
                }
            }
        }
        if (codeExists) {
            return Result.err(PositionError.CODE_EXISTS);
        }

        List<PositionMember> safeMembers = members == null ? List.of() : members;
        Set<String> seenUsers = new HashSet<>();
        for (PositionMember member : safeMembers) {
            if (member == null) {
                return Result.err(PositionError.DUPLICATE_MEMBER);
            }
            String userId = member.userId() == null ? "" : member.userId().trim();
            if (userId.isEmpty() || !seenUsers.add(userId)) {
                return Result.err(PositionError.DUPLICATE_MEMBER);
            }
        }

        if (!menusExist) {
            return Result.err(PositionError.MENU_NOT_FOUND);
        }
        if (!usersExist) {
            return Result.err(PositionError.USER_NOT_FOUND);
        }
        if (!organizationsExist) {
            return Result.err(PositionError.ORGANIZATION_NOT_FOUND);
        }

        // Position members inherit position-level data scope; clear member-level scopes.
        List<PositionMember> normalizedMembers = safeMembers.stream()
                .map(m -> new PositionMember(m.userId().trim(), Set.of()))
                .toList();

        Set<String> normalizedMenus = menuIds == null
                ? Set.of()
                : menuIds.stream().map(String::trim).collect(Collectors.toSet());
        Set<String> normalizedScope = positionScope.stream()
                .map(String::trim)
                .collect(Collectors.toSet());

        PositionGroup group = new PositionGroup(id, code.trim(), name.trim(), organizationId.trim());
        return Result.ok(new PositionDetail(group, normalizedMenus, normalizedScope, normalizedMembers));
    }
}
