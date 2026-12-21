package dev.perecollet.agentoffice.domain.model;

import java.time.Duration;

/** How long a session can go without receiving an event before it is idle. */
public record IdleLimit(Duration value) {

	public IdleLimit {
		if (value == null || value.isZero() || value.isNegative()) {
			throw new IllegalArgumentException("The idle limit must be a positive duration");
		}
	}

}
