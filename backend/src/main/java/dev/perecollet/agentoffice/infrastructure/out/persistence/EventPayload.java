package dev.perecollet.agentoffice.infrastructure.out.persistence;

import java.time.Instant;
import java.util.UUID;

import dev.perecollet.agentoffice.domain.model.HookEvent;
import dev.perecollet.agentoffice.domain.model.ToolUse;

/** The JSON stored with each event. Renaming a field here breaks the rows already stored. */
record EventPayload(String agentId, String agentType, Tool tool, String source, String model, String reason,
		String trigger, String notificationType) {

	record Tool(String name, String useId, String path, String command, String description, String subagentType,
			Long durationMs, Boolean interrupted) {

		private static Tool from(ToolUse tool) {
			return new Tool(tool.name(), tool.useId(), tool.path(), tool.command(), tool.description(),
					tool.subagentType(), tool.durationMs(), tool.interrupted());
		}

		private ToolUse toDomain() {
			return new ToolUse(name, useId, path, command, description, subagentType, durationMs, interrupted);
		}

	}

	static EventPayload from(HookEvent event) {
		return new EventPayload(event.agentId(), event.agentType(),
				event.tool() != null ? Tool.from(event.tool()) : null, event.source(), event.model(), event.reason(),
				event.trigger(), event.notificationType());
	}

	HookEvent toEvent(UUID id, String type, Instant occurredAt, String sessionId, String project) {
		return new HookEvent(id, type, occurredAt, sessionId, project, agentId, agentType,
				tool != null ? tool.toDomain() : null, source, model, reason, trigger, notificationType);
	}

}
