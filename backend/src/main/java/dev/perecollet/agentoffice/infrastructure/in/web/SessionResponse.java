package dev.perecollet.agentoffice.infrastructure.in.web;

import java.time.Instant;

import dev.perecollet.agentoffice.domain.model.Session;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(SnakeCaseStrategy.class)
record SessionResponse(String id, String project, String state, Instant startedAt, Instant endedAt) {

	static SessionResponse from(Session session) {
		return new SessionResponse(session.id(), session.project().name(), session.state().name(), session.startedAt(),
				session.endedAt());
	}

}
