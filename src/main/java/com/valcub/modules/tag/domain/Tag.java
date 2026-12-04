package com.valcub.modules.tag.domain;

import java.time.Instant;

/**
 * Simple CRUD supporting-domain model (no state machine / Decider required).
 */
public record Tag(long id, String name, Instant createdAt) {
}
