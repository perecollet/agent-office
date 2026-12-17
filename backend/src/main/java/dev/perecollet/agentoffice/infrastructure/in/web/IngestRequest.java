package dev.perecollet.agentoffice.infrastructure.in.web;

import java.time.Instant;
import java.util.UUID;

import dev.perecollet.agentoffice.domain.model.HookEvent;
import dev.perecollet.agentoffice.domain.model.ToolUse;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/** The JSON sent by the hook. Any field not listed here is dropped while parsing. */
@JsonNaming(SnakeCaseStrategy.class)
record IngestRequest(@NotNull UUID eventId, @NotNull @Pattern(regexp = UTC_WITH_MILLISECONDS) String occurredAt,
		@NotBlank String project, @NotBlank String sessionId, @NotBlank String hookEventName, String agentId,
		String agentType, String toolName, String toolUseId, ToolInput toolInput, Long durationMs, Boolean isInterrupt,
		String source, String model, String reason, String trigger, String notificationType) {

	private static final String UTC_WITH_MILLISECONDS = "\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d{3}Z";

	@JsonNaming(SnakeCaseStrategy.class)
	record ToolInput(String filePath, String notebookPath, String path, String command, String description,
			String subagentType) {

		private String anyPath() {
			if (filePath != null) {
				return filePath;
			}
			return notebookPath != null ? notebookPath : path;
		}

	}

	/** @throws java.time.format.DateTimeParseException if the time has the right format but does not exist */
	HookEvent toEvent() {
		return new HookEvent(eventId, hookEventName, Instant.parse(occurredAt), sessionId, project, agentId, agentType,
				toolUse(), source, model, reason, trigger, notificationType);
	}

	private ToolUse toolUse() {
		if (toolName == null) {
			return null;
		}
		ToolInput input = toolInput != null ? toolInput : new ToolInput(null, null, null, null, null, null);
		return new ToolUse(toolName, toolUseId, input.anyPath(), input.command(), input.description(),
				input.subagentType(), durationMs, isInterrupt);
	}

}
