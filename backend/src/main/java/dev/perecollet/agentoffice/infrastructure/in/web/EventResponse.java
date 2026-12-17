package dev.perecollet.agentoffice.infrastructure.in.web;

import java.time.Instant;
import java.util.UUID;

import dev.perecollet.agentoffice.domain.model.HookEvent;
import dev.perecollet.agentoffice.domain.model.StoredEvent;
import dev.perecollet.agentoffice.domain.model.ToolUse;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/** @param sequence also the id of the event in the stream */
@JsonNaming(SnakeCaseStrategy.class)
record EventResponse(long sequence, UUID eventId, String type, Instant occurredAt, String agentId, String agentType,
		Tool tool, String source, String model, String reason, String trigger, String notificationType) {

	@JsonNaming(SnakeCaseStrategy.class)
	record Tool(String name, String useId, String path, String command, String description, String subagentType,
			Long durationMs, Boolean interrupted) {

		private static Tool from(ToolUse tool) {
			return new Tool(tool.name(), tool.useId(), tool.path(), tool.command(), tool.description(),
					tool.subagentType(), tool.durationMs(), tool.interrupted());
		}

	}

	static EventResponse from(StoredEvent stored) {
		HookEvent event = stored.event();
		return new EventResponse(stored.sequence(), event.id(), event.type(), event.occurredAt(), event.agentId(),
				event.agentType(), event.tool() != null ? Tool.from(event.tool()) : null, event.source(),
				event.model(), event.reason(), event.trigger(), event.notificationType());
	}

}
