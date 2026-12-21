package dev.perecollet.agentoffice.domain.model;

import java.time.Instant;

/**
 * One Claude Code session. It stays in the project of its first event, even if it moves to another
 * directory later.
 *
 * @param startedAt time of the oldest event received, because the start of the session can be lost
 * @param endedAt null while the session is active
 * @param lastEventReceivedAt when the server received the last new event. It is not {@code occurredAt}, which comes
 * from the clock of the laptop, and it never moves back
 */
public record Session(Project project, String id, SessionState state, Instant startedAt, Instant endedAt,
		Instant lastEventReceivedAt) {

	public static Session startedBy(HookEvent event, Project project, Instant receivedAt) {
		return new Session(project, event.sessionId(), SessionState.ACTIVE, event.occurredAt(), null, receivedAt);
	}

	/** Compares times because events can arrive out of order. A resumed session is active again. */
	public Session apply(HookEvent event, Instant receivedAt) {
		Instant time = event.occurredAt();
		Instant start = time.isBefore(startedAt) ? time : startedAt;
		Instant received = receivedAt.isAfter(lastEventReceivedAt) ? receivedAt : lastEventReceivedAt;
		boolean afterEnd = endedAt == null || time.isAfter(endedAt);
		if (afterEnd && event.type().equals("SessionEnd")) {
			return new Session(project, id, SessionState.ENDED, start, time, received);
		}
		if (afterEnd && event.type().equals("SessionStart")) {
			return new Session(project, id, SessionState.ACTIVE, start, null, received);
		}
		return new Session(project, id, state, start, endedAt, received);
	}

	/** Active means not ended and with an event received within the limit, which still counts when it is reached. */
	public boolean isActive(Instant now, IdleLimit limit) {
		return state == SessionState.ACTIVE && !lastEventReceivedAt.isBefore(now.minus(limit.value()));
	}

}
