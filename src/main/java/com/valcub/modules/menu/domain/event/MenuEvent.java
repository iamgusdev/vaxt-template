package com.valcub.modules.menu.domain.event;

import com.valcub.modules.menu.domain.model.MenuKind;
import com.valcub.vaxt.kernel.DomainEvent;

import java.time.Instant;
import java.util.List;

/**
 * Domain events emitted by {@code MenuDecider}.
 */
public sealed interface MenuEvent extends DomainEvent
        permits MenuEvent.MenuCreated, MenuEvent.MenuUpdated, MenuEvent.MenusReordered, MenuEvent.MenuDeleted {

    record MenuCreated(String menuId, String parentId, MenuKind kind, Instant occurredAt) implements MenuEvent {
    }

    record MenuUpdated(String menuId, String parentId, MenuKind kind, Instant occurredAt) implements MenuEvent {
    }

    record MenusReordered(String parentId, List<String> orderedIds, Instant occurredAt) implements MenuEvent {
        public MenusReordered {
            orderedIds = List.copyOf(orderedIds);
        }
    }

    record MenuDeleted(String menuId, Instant occurredAt) implements MenuEvent {
    }
}
