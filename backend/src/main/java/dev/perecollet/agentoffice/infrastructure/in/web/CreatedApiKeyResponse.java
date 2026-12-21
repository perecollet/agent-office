package dev.perecollet.agentoffice.infrastructure.in.web;

import java.time.Instant;

import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/** Stub for #33: the record has no {@code toString} that hides the key yet. */
@JsonNaming(SnakeCaseStrategy.class)
record CreatedApiKeyResponse(String id, String key, String prefix, Instant createdAt) {

}
