package com.valcub.modules.position.domain;

import com.valcub.modules.position.domain.error.PositionError;
import com.valcub.modules.position.domain.event.PositionEvent;
import com.valcub.modules.position.domain.model.PositionDetail;
import com.valcub.modules.position.domain.model.PositionGroup;
import com.valcub.modules.position.domain.model.PositionMember;
import com.valcub.modules.position.domain.rule.PositionDecider;
import com.valcub.vaxt.kernel.CommandOutcome;
import com.valcub.vaxt.kernel.Result;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Zero-Spring, zero-Mock pure unit tests for {@link PositionDecider}.
 */
class PositionDeciderTest {

    private static final Instant NOW = Instant.parse("2026-12-04T08:00:00Z");

    @Test
    void createRequiresOrganizationAndPositionScopeAndClearsMemberScopes() {
        List<PositionMember> members = List.of(new PositionMember("1", Set.of("org-root", "org-child")));

        Result<CommandOutcome<PositionDetail, PositionEvent>, PositionError> result = PositionDecider.create(
                "pos-1",
                "  lead-dev  ",
                "  Tech Lead  ",
                "org-root",
                Set.of("system-positions"),
                Set.of("org-root"),
                members,
                false,
                true,
                true,
                true,
                NOW
        );

        assertThat(result.isOk()).isTrue();
        CommandOutcome<PositionDetail, PositionEvent> outcome = result.fold(v -> v, e -> null);
        assertThat(outcome.newState().group())
                .isEqualTo(new PositionGroup("pos-1", "lead-dev", "Tech Lead", "org-root"));
        assertThat(outcome.newState().organizationIds()).containsExactly("org-root");
        assertThat(outcome.newState().members()).containsExactly(new PositionMember("1", Set.of()));
        assertThat(outcome.events()).containsExactly(
                new PositionEvent.PositionCreated("pos-1", "lead-dev", "Tech Lead", "org-root", NOW)
        );
    }

    @Test
    void createRejectsMissingOrganizationOrEmptyPositionScopeOrDuplicateMembers() {
        PositionError orgErr = PositionDecider.create(
                "pos-1", "lead", "Lead", " ", Set.of(), Set.of("org-root"), List.of(),
                false, true, true, true, NOW
        ).fold(v -> null, e -> e);
        assertThat(orgErr).isEqualTo(PositionError.ORGANIZATION_REQUIRED);

        PositionError scopeErr = PositionDecider.create(
                "pos-1", "lead", "Lead", "org-root", Set.of(), Set.of(), List.of(),
                false, true, true, true, NOW
        ).fold(v -> null, e -> e);
        assertThat(scopeErr).isEqualTo(PositionError.EMPTY_POSITION_SCOPE);

        List<PositionMember> duplicates = List.of(
                new PositionMember("1", Set.of()),
                new PositionMember("1", Set.of())
        );
        PositionError dupErr = PositionDecider.create(
                "pos-1", "lead", "Lead", "org-root", Set.of(), Set.of("org-root"), duplicates,
                false, true, true, true, NOW
        ).fold(v -> null, e -> e);
        assertThat(dupErr).isEqualTo(PositionError.DUPLICATE_MEMBER);
    }

    @Test
    void updateAndDeleteEmitEvents() {
        PositionDetail current = new PositionDetail(
                new PositionGroup("pos-1", "lead", "Lead", "org-root"),
                Set.of("system-positions"),
                Set.of("org-root"),
                List.of(new PositionMember("1", Set.of()))
        );

        CommandOutcome<PositionDetail, PositionEvent> updated = PositionDecider.update(
                current, "lead-v2", "Lead V2", "org-root",
                Set.of("system-users"), Set.of("org-root"),
                List.of(new PositionMember("1", Set.of("ignored"))),
                false, true, true, true, NOW.plusSeconds(10)
        ).fold(v -> v, e -> null);

        assertThat(updated).isNotNull();
        assertThat(updated.newState().members()).containsExactly(new PositionMember("1", Set.of()));
        assertThat(updated.events()).containsExactly(
                new PositionEvent.PositionUpdated("pos-1", "lead-v2", "Lead V2", "org-root", NOW.plusSeconds(10))
        );

        CommandOutcome<PositionGroup, PositionEvent> deleted = PositionDecider.delete(
                updated.newState().group(), NOW.plusSeconds(20)
        ).fold(v -> v, e -> null);
        assertThat(deleted.events()).containsExactly(
                new PositionEvent.PositionDeleted("pos-1", NOW.plusSeconds(20))
        );
    }
}
