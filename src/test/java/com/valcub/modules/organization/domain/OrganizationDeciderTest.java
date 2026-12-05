package com.valcub.modules.organization.domain;

import com.valcub.modules.organization.domain.error.OrganizationError;
import com.valcub.modules.organization.domain.event.OrganizationEvent;
import com.valcub.modules.organization.domain.model.OrganizationNode;
import com.valcub.modules.organization.domain.rule.OrganizationDecider;
import com.valcub.modules.organization.domain.rule.OrganizationDecider.LevelUpdate;
import com.valcub.modules.organization.domain.rule.OrganizationDecider.OrganizationDraft;
import com.valcub.modules.organization.domain.rule.OrganizationDecider.OrganizationMutation;
import com.valcub.vaxt.kernel.CommandOutcome;
import com.valcub.vaxt.kernel.Result;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Zero-Spring, zero-Mock pure unit tests for {@link OrganizationDecider}.
 */
class OrganizationDeciderTest {

    private static final Instant NOW = Instant.parse("2026-12-04T08:00:00Z");

    private static List<OrganizationNode> sampleTree() {
        return List.of(
                new OrganizationNode("org-root", "0", "Headquarters", 1, true, 1L),
                new OrganizationNode("org-eng", "org-root", "Engineering", 2, true, 1L),
                new OrganizationNode("org-be", "org-eng", "Backend", 3, true, 1L),
                new OrganizationNode("org-sales", "org-root", "Sales", 2, true, 1L)
        );
    }

    @Test
    void createComputesLevelFromParent() {
        Result<CommandOutcome<OrganizationMutation, OrganizationEvent>, OrganizationError> result =
                OrganizationDecider.create(
                        "org-qa",
                        sampleTree(),
                        new OrganizationDraft("org-eng", " QA Team ", true),
                        2L,
                        NOW
                );

        assertThat(result.isOk()).isTrue();
        OrganizationMutation mutation = result.fold(CommandOutcome::newState, e -> null);
        assertThat(mutation.node().name()).isEqualTo("QA Team");
        assertThat(mutation.node().level()).isEqualTo(3);
        assertThat(mutation.cascadedLevelUpdates()).isEmpty();
    }

    @Test
    void updateReparentsAndCascadesDescendantLevels() {
        // Move org-eng (level 2) under org-sales (level 2) -> org-eng becomes level 3, org-be becomes level 4
        Result<CommandOutcome<OrganizationMutation, OrganizationEvent>, OrganizationError> result =
                OrganizationDecider.update(
                        "org-eng",
                        sampleTree(),
                        new OrganizationDraft("org-sales", "Engineering", true),
                        2L,
                        NOW
                );

        assertThat(result.isOk()).isTrue();
        OrganizationMutation mutation = result.fold(CommandOutcome::newState, e -> null);
        assertThat(mutation.node().level()).isEqualTo(3);
        assertThat(mutation.cascadedLevelUpdates()).containsExactly(new LevelUpdate("org-be", 4));
    }

    @Test
    void updateRejectsCycle() {
        OrganizationError cycle = OrganizationDecider.update(
                "org-eng",
                sampleTree(),
                new OrganizationDraft("org-be", "Engineering", true),
                2L,
                NOW
        ).fold(v -> null, e -> e);

        assertThat(cycle).isEqualTo(OrganizationError.INVALID_HIERARCHY);
    }

    @Test
    void deleteEnforcesReferencedAndLeafConstraints() {
        List<OrganizationNode> tree = sampleTree();

        OrganizationError referenced = OrganizationDecider.delete("org-be", tree, true, NOW)
                .fold(v -> null, e -> e);
        assertThat(referenced).isEqualTo(OrganizationError.REFERENCED);

        OrganizationError hasChildren = OrganizationDecider.delete("org-eng", tree, false, NOW)
                .fold(v -> null, e -> e);
        assertThat(hasChildren).isEqualTo(OrganizationError.HAS_CHILDREN);

        Result<OrganizationEvent.OrganizationDeleted, OrganizationError> ok =
                OrganizationDecider.delete("org-be", tree, false, NOW);
        assertThat(ok.isOk()).isTrue();
    }

    @Test
    void updatePreservesDisabledFlagWhenEnabledIsNullAndRejectsBlankName() {
        List<OrganizationNode> tree = List.of(
                new OrganizationNode("org-root", "0", "Headquarters", 1, true, 1L),
                new OrganizationNode("org-disabled", "org-root", "Disabled Dept", 2, false, 1L)
        );

        Result<CommandOutcome<OrganizationMutation, OrganizationEvent>, OrganizationError> updated =
                OrganizationDecider.update(
                        "org-disabled",
                        tree,
                        new OrganizationDraft("org-root", "Renamed Dept", null),
                        2L,
                        NOW
                );
        assertThat(updated.isOk()).isTrue();
        boolean preservedEnabled = updated.fold(o -> o.newState().node().enabled(), e -> true);
        assertThat(preservedEnabled).isFalse();

        OrganizationError blankName = OrganizationDecider.create(
                "org-blank",
                tree,
                new OrganizationDraft("org-root", "   ", true),
                2L,
                NOW
        ).fold(v -> null, e -> e);
        assertThat(blankName).isEqualTo(OrganizationError.INVALID_NAME);
    }
}
