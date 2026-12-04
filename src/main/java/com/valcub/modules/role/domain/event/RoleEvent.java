package com.valcub.modules.role.domain.event;

import com.valcub.vaxt.kernel.DomainEvent;

import java.time.Instant;

/**
 * Domain events emitted by {@code RoleDecider}.
 */
public sealed interface RoleEvent extends DomainEvent
        permits RoleEvent.RoleCreated, RoleEvent.RoleUpdated, RoleEvent.RoleDeleted {

    record RoleCreated(String roleId, String code, String name, Instant occurredAt) implements RoleEvent {
    }

    record RoleUpdated(String roleId, String code, String name, Instant occurredAt) implements RoleEvent {
    }

    record RoleDeleted(String roleId, Instant occurredAt) implements RoleEvent {
    }
}
