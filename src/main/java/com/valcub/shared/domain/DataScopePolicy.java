package com.valcub.shared.domain;

import java.util.Objects;
import java.util.Set;

/**
 * Pure domain model for data-page visibility and write-ownership scope.
 */
public sealed interface DataScopePolicy
        permits DataScopePolicy.All,
                DataScopePolicy.Self,
                DataScopePolicy.SelfOrg,
                DataScopePolicy.MenuOrgScope {

    record All() implements DataScopePolicy {
    }

    record Self() implements DataScopePolicy {
    }

    record SelfOrg() implements DataScopePolicy {
    }

    record MenuOrgScope() implements DataScopePolicy {
    }

    enum Kind {
        ALL,
        SELF,
        SELF_ORG,
        MENU_ORG_SCOPE
    }

    static DataScopePolicy of(Kind kind) {
        Objects.requireNonNull(kind, "kind");
        return switch (kind) {
            case ALL -> new All();
            case SELF -> new Self();
            case SELF_ORG -> new SelfOrg();
            case MENU_ORG_SCOPE -> new MenuOrgScope();
        };
    }

    default Kind kind() {
        return switch (this) {
            case All ignored -> Kind.ALL;
            case Self ignored -> Kind.SELF;
            case SelfOrg ignored -> Kind.SELF_ORG;
            case MenuOrgScope ignored -> Kind.MENU_ORG_SCOPE;
        };
    }

    /**
     * Evaluates whether a record with the given creator and organization belongs within this policy.
     */
    default boolean allowsRecord(
            String actorUserId,
            String actorDeptId,
            Set<String> mergedOrgIds,
            String recordCreatorId,
            String recordOrgId
    ) {
        return switch (this) {
            case All ignored -> true;
            case Self ignored -> actorUserId != null && !actorUserId.isBlank()
                    && actorUserId.equals(recordCreatorId);
            case SelfOrg ignored -> actorDeptId != null && !actorDeptId.isBlank()
                    && actorDeptId.equals(recordOrgId);
            case MenuOrgScope ignored -> recordOrgId != null && !recordOrgId.isBlank()
                    && mergedOrgIds != null && mergedOrgIds.contains(recordOrgId);
        };
    }
}
