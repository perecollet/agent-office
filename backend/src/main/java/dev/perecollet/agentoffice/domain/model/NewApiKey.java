package dev.perecollet.agentoffice.domain.model;

import java.time.Instant;

/** Stub for #33: signatures only. */
public record NewApiKey(ApiKey apiKey, String key) {

	public static NewApiKey generate(OwnerId owner, Instant now) {
		throw new UnsupportedOperationException("Not implemented: #33");
	}

}
