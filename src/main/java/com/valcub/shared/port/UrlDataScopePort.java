package com.valcub.shared.port;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Fine-grained read-only port that resolves the active roles, positions, per-source enabled
 * organization scopes, and merged organization scope granted to a user for an exact {@code PAGE}
 * menu URL ({@code sys_menu.path}).
 */
public interface UrlDataScopePort {

    record RoleScope(
            String roleId,
            String roleCode,
            String roleName,
            long memberId,
            Set<String> orgIds
    ) {
        public RoleScope {
            orgIds = orgIds == null ? Set.of() : Set.copyOf(orgIds);
        }
    }

    record PositionScope(
            String positionId,
            String positionCode,
            String positionName,
            Set<String> orgIds
    ) {
        public PositionScope {
            orgIds = orgIds == null ? Set.of() : Set.copyOf(orgIds);
        }
    }

    record UrlDataScope(
            String userId,
            String deptId,
            String menuId,
            String menuUrl,
            List<RoleScope> roles,
            List<PositionScope> positions,
            Set<String> mergedOrgIds
    ) {
        public UrlDataScope {
            roles = roles == null ? List.of() : List.copyOf(roles);
            positions = positions == null ? List.of() : List.copyOf(positions);
            mergedOrgIds = mergedOrgIds == null ? Set.of() : Set.copyOf(mergedOrgIds);
        }

        /**
         * Returns the union of enabled organization IDs granted specifically by the given role IDs.
         */
        public Set<String> orgIdsForRoles(Set<String> targetRoleIds) {
            if (targetRoleIds == null || targetRoleIds.isEmpty()) {
                return Set.of();
            }
            Set<String> result = new LinkedHashSet<>();
            for (RoleScope role : roles) {
                if (targetRoleIds.contains(role.roleId())) {
                    result.addAll(role.orgIds());
                }
            }
            return Set.copyOf(result);
        }

        /**
         * Returns the union of enabled organization IDs granted specifically by the given position IDs.
         */
        public Set<String> orgIdsForPositions(Set<String> targetPositionIds) {
            if (targetPositionIds == null || targetPositionIds.isEmpty()) {
                return Set.of();
            }
            Set<String> result = new LinkedHashSet<>();
            for (PositionScope position : positions) {
                if (targetPositionIds.contains(position.positionId())) {
                    result.addAll(position.orgIds());
                }
            }
            return Set.copyOf(result);
        }
    }

    /**
     * Resolves granted role scopes, position scopes, and their deduplicated union for the current
     * authenticated user (from {@code VaxtContext}) on an exact {@code PAGE} menu path.
     */
    Optional<UrlDataScope> resolve(String menuUrl);
}
