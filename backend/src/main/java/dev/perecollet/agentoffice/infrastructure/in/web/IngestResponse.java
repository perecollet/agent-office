package dev.perecollet.agentoffice.infrastructure.in.web;

import java.util.UUID;

import dev.perecollet.agentoffice.domain.model.HookEvent;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(SnakeCaseStrategy.class)
record IngestResponse(UUID eventId) {

	static IngestResponse from(HookEvent event) {
		return new IngestResponse(event.id());
	}

}
