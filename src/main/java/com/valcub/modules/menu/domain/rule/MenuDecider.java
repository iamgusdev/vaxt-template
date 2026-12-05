package com.valcub.modules.menu.domain.rule;

import com.valcub.modules.menu.domain.error.MenuError;
import com.valcub.modules.menu.domain.event.MenuEvent;
import com.valcub.modules.menu.domain.model.MenuKind;
import com.valcub.modules.menu.domain.model.MenuNode;
import com.valcub.shared.domain.DirectoryTree;
import com.valcub.vaxt.kernel.CommandOutcome;
import com.valcub.vaxt.kernel.Result;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Pure functional decider governing menu creation, updates, reordering, and deletion.
 * Zero Spring, IO, or persistence dependencies.
 */
public final class MenuDecider {

    private static final int MAX_DEPTH = 32;
    private static final Pattern PAGE_PATH_PATTERN = Pattern.compile("/[a-zA-Z0-9_-]+(/[a-zA-Z0-9_-]+)*");
    private static final Pattern PERMISSION_PATTERN = Pattern.compile("[a-zA-Z0-9_-]+(:[a-zA-Z0-9_-]+)+");

    public record MenuDraft(
            String parentId,
            String name,
            MenuKind kind,
            String path,
            String permission,
            Boolean visible,
            Boolean cacheable,
            Boolean openInNewTab,
            String icon
    ) {
    }

    private MenuDecider() {
    }

    public static Result<CommandOutcome<MenuNode, MenuEvent>, MenuError> create(
            String newId,
            List<MenuNode> existing,
            MenuDraft draft,
            long nextVersion,
            Instant now
    ) {
        return validateAndBuild(newId, existing, draft, null, nextVersion)
                .map(node -> CommandOutcome.of(
                        node,
                        new MenuEvent.MenuCreated(node.id(), node.parentId(), node.kind(), now)
                ));
    }

    public static Result<CommandOutcome<MenuNode, MenuEvent>, MenuError> update(
            String id,
            List<MenuNode> existing,
            MenuDraft draft,
            long nextVersion,
            Instant now
    ) {
        Optional<MenuNode> oldOpt = existing.stream().filter(m -> m.id().equals(id)).findFirst();
        if (oldOpt.isEmpty()) {
            return Result.err(MenuError.NOT_FOUND);
        }
        return validateAndBuild(id, existing, draft, oldOpt.get(), nextVersion)
                .map(node -> CommandOutcome.of(
                        node,
                        new MenuEvent.MenuUpdated(node.id(), node.parentId(), node.kind(), now)
                ));
    }

    public static Result<MenuEvent.MenusReordered, MenuError> reorder(
            String parentId,
            List<String> siblingIds,
            List<String> orderedIds,
            Instant now
    ) {
        if (!DirectoryTree.matchesSiblings(siblingIds, orderedIds)) {
            return Result.err(MenuError.INVALID_REORDER_SIBLINGS);
        }
        return Result.ok(new MenuEvent.MenusReordered(parentId, orderedIds, now));
    }

    public static Result<MenuEvent.MenuDeleted, MenuError> delete(
            String id,
            List<MenuNode> existing,
            boolean isReferenced,
            Instant now
    ) {
        boolean exists = existing.stream().anyMatch(m -> m.id().equals(id));
        if (!exists) {
            return Result.err(MenuError.NOT_FOUND);
        }
        if (isReferenced) {
            return Result.err(MenuError.REFERENCED);
        }
        boolean hasChildren = existing.stream().anyMatch(m -> id.equals(m.parentId()));
        if (hasChildren) {
            return Result.err(MenuError.HAS_CHILDREN);
        }
        return Result.ok(new MenuEvent.MenuDeleted(id, now));
    }

    public static boolean accepts(MenuKind parent, MenuKind child) {
        if (child == null) {
            return false;
        }
        return switch (child) {
            case DIRECTORY, PAGE -> parent == null || parent == MenuKind.DIRECTORY;
            case BUTTON -> parent == MenuKind.PAGE;
        };
    }

    private static Result<MenuNode, MenuError> validateAndBuild(
            String id,
            List<MenuNode> existing,
            MenuDraft draft,
            MenuNode old,
            long version
    ) {
        if (draft == null || draft.name() == null || draft.name().isBlank()) {
            return Result.err(MenuError.INVALID_NAME);
        }
        if (draft.kind() == null) {
            return Result.err(MenuError.INVALID_KIND);
        }

        if (DirectoryTree.from(existing, MenuNode::id, MenuNode::parentId)
                .place(id, draft.parentId(), MAX_DEPTH).isEmpty()) {
            return Result.err(MenuError.INVALID_HIERARCHY);
        }

        MenuKind parentKind = null;
        if (!DirectoryTree.ROOT.equals(draft.parentId())) {
            Optional<MenuNode> parent = existing.stream()
                    .filter(m -> m.id().equals(draft.parentId()))
                    .findFirst();
            if (parent.isEmpty()) {
                return Result.err(MenuError.INVALID_HIERARCHY);
            }
            parentKind = parent.get().kind();
        }

        if (!accepts(parentKind, draft.kind())) {
            return Result.err(MenuError.INVALID_PARENT_KIND);
        }

        boolean childrenValid = existing.stream()
                .filter(m -> id.equals(m.parentId()))
                .allMatch(child -> accepts(draft.kind(), child.kind()));
        if (!childrenValid) {
            return Result.err(MenuError.INVALID_CHILD_KIND);
        }

        if (draft.kind() == MenuKind.PAGE) {
            if (draft.path() == null || !PAGE_PATH_PATTERN.matcher(draft.path()).matches()) {
                return Result.err(MenuError.INVALID_PATH);
            }
            boolean duplicatePath = existing.stream()
                    .anyMatch(m -> !m.id().equals(id) && draft.path().equals(m.path()));
            if (duplicatePath) {
                return Result.err(MenuError.DUPLICATE_PATH);
            }
        }

        if (draft.kind() == MenuKind.BUTTON) {
            if (draft.permission() == null || !PERMISSION_PATTERN.matcher(draft.permission()).matches()) {
                return Result.err(MenuError.INVALID_PERMISSION);
            }
            boolean duplicatePermission = existing.stream()
                    .anyMatch(m -> !m.id().equals(id) && draft.permission().equals(m.permission()));
            if (duplicatePermission) {
                return Result.err(MenuError.DUPLICATE_PERMISSION);
            }
        }

        int sortOrder = old != null && old.parentId().equals(draft.parentId())
                ? old.sortOrder()
                : nextOrder(existing, draft.parentId());
        String path = draft.kind() == MenuKind.PAGE ? draft.path() : null;
        String permission = draft.kind() == MenuKind.BUTTON ? draft.permission() : null;
        boolean visible = draft.kind() == MenuKind.BUTTON
                || (draft.visible() != null ? draft.visible() : old == null || old.visible());
        boolean cacheable = draft.kind() == MenuKind.PAGE
                && (draft.cacheable() != null ? draft.cacheable()
                : old == null || old.kind() != MenuKind.PAGE || old.cacheable());
        boolean openInNewTab = draft.kind() == MenuKind.PAGE
                && (draft.openInNewTab() != null ? draft.openInNewTab() : old != null && old.openInNewTab());
        String icon = old == null ? null : old.icon();
        if (draft.icon() != null) {
            icon = draft.icon().isBlank() ? null : draft.icon().trim();
        }

        return Result.ok(new MenuNode(
                id,
                draft.parentId(),
                draft.name().trim(),
                draft.kind(),
                path,
                permission,
                sortOrder,
                visible,
                cacheable,
                openInNewTab,
                icon,
                version
        ));
    }

    private static int nextOrder(List<MenuNode> existing, String parentId) {
        return existing.stream()
                .filter(m -> parentId.equals(m.parentId()))
                .mapToInt(MenuNode::sortOrder)
                .max()
                .orElse(-1) + 1;
    }
}
