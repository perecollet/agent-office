package dev.perecollet.agentoffice.domain.model;

import java.time.Instant;

/** Stub for #33: signatures only. */
public record ApiKey(ApiKeyId id, OwnerId owner, String prefix, String hash, Instant createdAt, Instant revokedAt) {

	public boolean isActive() {
		throw new UnsupportedOperationException("Not implemented: #33");
	}

	public ApiKey revoke(Instant at) {
		throw new UnsupportedOperationException("Not implemented: #33");
	}

	public static String hashOf(String key) {
		throw new UnsupportedOperationException("Not implemented: #33");
	}

}
