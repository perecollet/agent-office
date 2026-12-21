package dev.perecollet.agentoffice.infrastructure.in.web;

import java.time.Instant;

import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/** Stub for #33. */
@JsonNaming(SnakeCaseStrategy.class)
record ApiKeyResponse(String id, String prefix, Instant createdAt, Instant revokedAt) {

}
