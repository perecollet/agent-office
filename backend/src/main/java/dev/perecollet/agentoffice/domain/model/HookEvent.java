package dev.perecollet.agentoffice.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * One event sent by the Claude Code hook. The type is free text, so that the events of a new Claude
 * Code version are kept. Every text is cut here, so a longer one can never be logged or stored.
 *
 * @param occurredAt gives the real order, because events can arrive out of order
 * @param tool null when the event is not about a tool
 */
public record HookEvent(UUID id, String type, Instant occurredAt, String sessionId, String project, String agentId,
		String agentType, ToolUse tool, String source, String model, String reason, String trigger,
		String notificationType) {

	private static final int MAX_CHARACTERS = 200;

	public HookEvent {
		type = cut(type);
		sessionId = cut(sessionId);
		project = cut(project);
		agentId = cut(agentId);
		agentType = cut(agentType);
		source = cut(source);
		model = cut(model);
		reason = cut(reason);
		trigger = cut(trigger);
		notificationType = cut(notificationType);
		if (id == null || occurredAt == null || isBlank(type) || isBlank(sessionId) || isBlank(project)) {
			throw new IllegalArgumentException("An event needs an id, a type, a time, a session and a project");
		}
	}

	/**
	 * Counts code points, like the hook, so that an emoji is never cut in half. Also removes the NUL
	 * character, which Postgres cannot store.
	 */
	static String cut(String text) {
		if (text == null) {
			return null;
		}
		text = text.replace("\0", "");
		if (text.codePointCount(0, text.length()) <= MAX_CHARACTERS) {
			return text;
		}
		return text.substring(0, text.offsetByCodePoints(0, MAX_CHARACTERS));
	}

	private static boolean isBlank(String text) {
		return text == null || text.isBlank();
	}

}
