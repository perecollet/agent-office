package dev.perecollet.agentoffice.domain.model;

import java.time.Instant;

/**
 * One Claude Code session. It stays in the project of its first event, even if it moves to another
 * directory later.
 *
 * @param startedAt time of the oldest event received, because the start of the session can be lost
 * @param endedAt null while the session is active
 */
public record Session(Project project, String id, SessionState state, Instant startedAt, Instant endedAt) {

	public static Session startedBy(HookEvent event, Project project) {
		return new Session(project, event.sessionId(), SessionState.ACTIVE, event.occurredAt(), null);
	}

	/** Events can arrive out of order, so only their time decides. A resumed session is active again. */
	public Session apply(HookEvent event) {
		Instant time = event.occurredAt();
		Instant start = time.isBefore(startedAt) ? time : startedAt;
		boolean afterEnd = endedAt == null || time.isAfter(endedAt);
		if (afterEnd && event.type().equals("SessionEnd")) {
			return new Session(project, id, SessionState.ENDED, start, time);
		}
		if (afterEnd && event.type().equals("SessionStart")) {
			return new Session(project, id, SessionState.ACTIVE, start, null);
		}
		return new Session(project, id, state, start, endedAt);
	}

}
