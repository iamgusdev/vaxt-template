package com.valcub.modules.menu.domain;

import com.valcub.modules.menu.domain.error.MenuError;
import com.valcub.modules.menu.domain.event.MenuEvent;
import com.valcub.modules.menu.domain.model.MenuKind;
import com.valcub.modules.menu.domain.model.MenuNode;
import com.valcub.modules.menu.domain.rule.MenuDecider;
import com.valcub.modules.menu.domain.rule.MenuDecider.MenuDraft;
import com.valcub.vaxt.kernel.CommandOutcome;
import com.valcub.vaxt.kernel.Result;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Zero-Spring, zero-Mock pure unit tests for {@link MenuDecider}.
 */
class MenuDeciderTest {

    private static final Instant NOW = Instant.parse("2026-12-04T08:00:00Z");

    private static List<MenuNode> sampleTree() {
        return List.of(
                new MenuNode("dir-1", "0", "System", MenuKind.DIRECTORY, null, null, 0, true, false, false, "settings", 1L),
                new MenuNode("page-1", "dir-1", "Users", MenuKind.PAGE, "/system/users", null, 0, true, true, false, "users", 1L),
                new MenuNode("btn-1", "page-1", "Create User", MenuKind.BUTTON, null, "system:users:create", 0, true, false, false, null, 1L)
        );
    }

    @Test
    void createDirectoryPageAndButtonEnforceParentKindAndFormats() {
        List<MenuNode> existing = sampleTree();

        // Valid page under directory
        Result<CommandOutcome<MenuNode, MenuEvent>, MenuError> okPage = MenuDecider.create(
                "page-2",
                existing,
                new MenuDraft("dir-1", " Roles ", MenuKind.PAGE, "/system/roles", null, null, null, null, "shield"),
                2L,
                NOW
        );
        assertThat(okPage.isOk()).isTrue();
        MenuNode page = okPage.fold(CommandOutcome::newState, e -> null);
        assertThat(page.name()).isEqualTo("Roles");
        assertThat(page.sortOrder()).isEqualTo(1);
        assertThat(page.visible()).isTrue();
        assertThat(page.cacheable()).isTrue();

        // Button under directory is rejected
        MenuError btnUnderDir = MenuDecider.create(
                "btn-bad",
                existing,
                new MenuDraft("dir-1", "Bad Button", MenuKind.BUTTON, null, "system:bad:act", null, null, null, null),
                2L,
                NOW
        ).fold(v -> null, e -> e);
        assertThat(btnUnderDir).isEqualTo(MenuError.INVALID_PARENT_KIND);

        // Page under page is rejected
        MenuError pageUnderPage = MenuDecider.create(
                "page-bad",
                existing,
                new MenuDraft("page-1", "Sub Page", MenuKind.PAGE, "/system/users/sub", null, null, null, null, null),
                2L,
                NOW
        ).fold(v -> null, e -> e);
        assertThat(pageUnderPage).isEqualTo(MenuError.INVALID_PARENT_KIND);

        // Invalid page path is rejected
        MenuError badPath = MenuDecider.create(
                "page-bad-path",
                existing,
                new MenuDraft("dir-1", "Bad Path", MenuKind.PAGE, "no-leading-slash", null, null, null, null, null),
                2L,
                NOW
        ).fold(v -> null, e -> e);
        assertThat(badPath).isEqualTo(MenuError.INVALID_PATH);

        // Invalid button permission is rejected
        MenuError badPerm = MenuDecider.create(
                "btn-bad-perm",
                existing,
                new MenuDraft("page-1", "Bad Perm", MenuKind.BUTTON, null, "singleword", null, null, null, null),
                2L,
                NOW
        ).fold(v -> null, e -> e);
        assertThat(badPerm).isEqualTo(MenuError.INVALID_PERMISSION);
    }

    @Test
    void updateRejectsChildKindMismatchAndCycle() {
        List<MenuNode> existing = sampleTree();

        // Changing dir-1 to PAGE breaks child page-1 (PAGE cannot contain PAGE)
        MenuError childMismatch = MenuDecider.update(
                "dir-1",
                existing,
                new MenuDraft("0", "System", MenuKind.PAGE, "/system-page", null, null, null, null, null),
                2L,
                NOW
        ).fold(v -> null, e -> e);
        assertThat(childMismatch).isEqualTo(MenuError.INVALID_CHILD_KIND);

        // Moving dir-1 under its own descendant page-1 creates a cycle
        MenuError cycle = MenuDecider.update(
                "dir-1",
                existing,
                new MenuDraft("page-1", "System", MenuKind.DIRECTORY, null, null, null, null, null, null),
                2L,
                NOW
        ).fold(v -> null, e -> e);
        assertThat(cycle).isEqualTo(MenuError.INVALID_HIERARCHY);
    }

    @Test
    void reorderAndDeleteEnforceSiblingsAndLeafConstraint() {
        List<MenuNode> existing = sampleTree();

        MenuError badReorder = MenuDecider.reorder("dir-1", List.of("page-1", "page-2"), List.of("page-1"), NOW)
                .fold(v -> null, e -> e);
        assertThat(badReorder).isEqualTo(MenuError.INVALID_REORDER_SIBLINGS);

        Result<MenuEvent.MenusReordered, MenuError> okReorder =
                MenuDecider.reorder("dir-1", List.of("page-1", "page-2"), List.of("page-2", "page-1"), NOW);
        assertThat(okReorder.isOk()).isTrue();

        MenuError referenced = MenuDecider.delete("btn-1", existing, true, NOW).fold(v -> null, e -> e);
        assertThat(referenced).isEqualTo(MenuError.REFERENCED);

        MenuError hasChildren = MenuDecider.delete("page-1", existing, false, NOW).fold(v -> null, e -> e);
        assertThat(hasChildren).isEqualTo(MenuError.HAS_CHILDREN);

        Result<MenuEvent.MenuDeleted, MenuError> okDelete = MenuDecider.delete("btn-1", existing, false, NOW);
        assertThat(okDelete.isOk()).isTrue();
    }
}
