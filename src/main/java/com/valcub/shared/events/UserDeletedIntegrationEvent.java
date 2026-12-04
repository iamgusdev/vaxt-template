package com.valcub.shared.events;

import com.valcub.vaxt.kernel.DomainEvent;

import java.time.Instant;

/**
 * Integration event emitted after a user account is deleted so authorization modules
 * can clean up memberships and data scopes without cross-module SQL writes.
 */
public record UserDeletedIntegrationEvent(String userId, Instant occurredAt) implements DomainEvent {
}
