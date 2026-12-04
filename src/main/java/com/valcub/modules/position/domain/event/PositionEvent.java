package com.valcub.modules.position.domain.event;

import com.valcub.vaxt.kernel.DomainEvent;

import java.time.Instant;

/**
 * Domain events emitted by {@code PositionDecider}.
 */
public sealed interface PositionEvent extends DomainEvent
        permits PositionEvent.PositionCreated, PositionEvent.PositionUpdated, PositionEvent.PositionDeleted {

    record PositionCreated(
            String positionId,
            String code,
            String name,
            String organizationId,
            Instant occurredAt
    ) implements PositionEvent {
    }

    record PositionUpdated(
            String positionId,
            String code,
            String name,
            String organizationId,
            Instant occurredAt
    ) implements PositionEvent {
    }

    record PositionDeleted(String positionId, Instant occurredAt) implements PositionEvent {
    }
}
