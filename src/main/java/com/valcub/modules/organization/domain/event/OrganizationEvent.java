package com.valcub.modules.organization.domain.event;

import com.valcub.vaxt.kernel.DomainEvent;

import java.time.Instant;

/**
 * Domain events emitted by {@code OrganizationDecider}.
 */
public sealed interface OrganizationEvent extends DomainEvent
        permits OrganizationEvent.OrganizationCreated,
        OrganizationEvent.OrganizationUpdated,
        OrganizationEvent.OrganizationDeleted {

    record OrganizationCreated(String organizationId, String parentId, int level, Instant occurredAt)
            implements OrganizationEvent {
    }

    record OrganizationUpdated(String organizationId, String parentId, int level, Instant occurredAt)
            implements OrganizationEvent {
    }

    record OrganizationDeleted(String organizationId, Instant occurredAt)
            implements OrganizationEvent {
    }
}
