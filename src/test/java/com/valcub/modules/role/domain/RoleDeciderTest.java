package com.valcub.modules.role.domain;

import com.valcub.modules.role.domain.error.RoleError;
import com.valcub.modules.role.domain.event.RoleEvent;
import com.valcub.modules.role.domain.model.RoleDetail;
import com.valcub.modules.role.domain.model.RoleGroup;
import com.valcub.modules.role.domain.model.RoleMember;
import com.valcub.modules.role.domain.rule.RoleDecider;
import com.valcub.vaxt.kernel.CommandOutcome;
import com.valcub.vaxt.kernel.Result;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Zero-Spring, zero-Mock pure unit tests for {@link RoleDecider}.
 */
class RoleDeciderTest {

    private static final Instant NOW = Instant.parse("2026-12-04T08:00:00Z");

    @Test
    void createTrimsCodeAndNameAndEmitsRoleCreated() {
        List<RoleMember> members = List.of(new RoleMember("1", Set.of("org-root")));

        Result<CommandOutcome<RoleDetail, RoleEvent>, RoleError> result = RoleDecider.create(
                "role-1",
                "  auditor  ",
                "  System Auditor  ",
                Set.of("system-roles"),
                members,
                false,
                true,
                true,
                true,
                NOW
        );

        assertThat(result.isOk()).isTrue();
        CommandOutcome<RoleDetail, RoleEvent> outcome = result.fold(v -> v, e -> null);
        assertThat(outcome.newState().group()).isEqualTo(new RoleGroup("role-1", "auditor", "System Auditor"));
        assertThat(outcome.newState().menuIds()).containsExactly("system-roles");
        assertThat(outcome.newState().members()).hasSize(1);
        assertThat(outcome.events()).containsExactly(
                new RoleEvent.RoleCreated("role-1", "auditor", "System Auditor", NOW)
        );
    }

    @Test
    void createRejectsDuplicateMembersAndEmptyMemberScope() {
        List<RoleMember> duplicates = List.of(
                new RoleMember("1", Set.of("org-root")),
                new RoleMember("1", Set.of("org-root"))
        );
        RoleError duplicateError = RoleDecider.create(
                "role-1", "auditor", "Auditor", Set.of(), duplicates,
                false, true, true, true, NOW
        ).fold(v -> null, e -> e);
        assertThat(duplicateError).isEqualTo(RoleError.DUPLICATE_MEMBER);

        List<RoleMember> emptyScope = List.of(new RoleMember("1", Set.of()));
        RoleError emptyScopeError = RoleDecider.create(
                "role-1", "auditor", "Auditor", Set.of(), emptyScope,
                false, true, true, true, NOW
        ).fold(v -> null, e -> e);
        assertThat(emptyScopeError).isEqualTo(RoleError.EMPTY_MEMBER_SCOPE);
    }

    @Test
    void createRejectsMissingReferencedEntitiesAndDuplicateCode() {
        List<RoleMember> members = List.of(new RoleMember("1", Set.of("org-root")));

        RoleError codeErr = RoleDecider.create("r1", "code", "name", Set.of("m1"), members,
                true, true, true, true, NOW).fold(v -> null, e -> e);
        assertThat(codeErr).isEqualTo(RoleError.CODE_EXISTS);
        RoleError menuErr = RoleDecider.create("r1", "code", "name", Set.of("m1"), members,
                false, false, true, true, NOW).fold(v -> null, e -> e);
        assertThat(menuErr).isEqualTo(RoleError.MENU_NOT_FOUND);
        RoleError userErr = RoleDecider.create("r1", "code", "name", Set.of("m1"), members,
                false, true, false, true, NOW).fold(v -> null, e -> e);
        assertThat(userErr).isEqualTo(RoleError.USER_NOT_FOUND);
        RoleError orgErr = RoleDecider.create("r1", "code", "name", Set.of("m1"), members,
                false, true, true, false, NOW).fold(v -> null, e -> e);
        assertThat(orgErr).isEqualTo(RoleError.ORGANIZATION_NOT_FOUND);
    }

    @Test
    void updateAndDeleteEmitEvents() {
        RoleDetail current = new RoleDetail(
                new RoleGroup("role-1", "auditor", "Auditor"),
                Set.of("system-roles"),
                List.of(new RoleMember("1", Set.of("org-root")))
        );

        CommandOutcome<RoleDetail, RoleEvent> updated = RoleDecider.update(
                current, "auditor-v2", "Auditor V2", Set.of("system-users"),
                List.of(new RoleMember("1", Set.of("org-root"))),
                false, true, true, true, NOW.plusSeconds(10)
        ).fold(v -> v, e -> null);

        assertThat(updated).isNotNull();
        assertThat(updated.newState().group().code()).isEqualTo("auditor-v2");
        assertThat(updated.events()).containsExactly(
                new RoleEvent.RoleUpdated("role-1", "auditor-v2", "Auditor V2", NOW.plusSeconds(10))
        );

        CommandOutcome<RoleGroup, RoleEvent> deleted = RoleDecider.delete(
                updated.newState().group(), NOW.plusSeconds(20)
        ).fold(v -> v, e -> null);
        assertThat(deleted.events()).containsExactly(
                new RoleEvent.RoleDeleted("role-1", NOW.plusSeconds(20))
        );
    }
}
