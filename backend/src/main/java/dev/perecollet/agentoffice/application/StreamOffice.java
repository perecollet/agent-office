package dev.perecollet.agentoffice.application;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.StoredEvent;
import dev.perecollet.agentoffice.domain.port.EventStore;
import dev.perecollet.agentoffice.domain.port.EventStream;
import dev.perecollet.agentoffice.domain.port.LiveUpdates;
import dev.perecollet.agentoffice.domain.port.SessionRepository;
import org.springframework.stereotype.Service;

@Service
public class StreamOffice {

	private final SessionRepository sessions;

	private final EventStore events;

	private final LiveUpdates liveUpdates;

	public StreamOffice(SessionRepository sessions, EventStore events, LiveUpdates liveUpdates) {
		this.sessions = sessions;
		this.events = events;
		this.liveUpdates = liveUpdates;
	}

	/**
	 * Sends the events with a higher sequence number and then the new ones as they are recorded.
	 * @param afterSequence the last one the client has, or 0 to get the session from the start
	 * @throws SessionNotFoundException if the owner has no such session
	 */
	public void execute(OwnerId owner, String sessionId, long afterSequence, EventStream stream) {
		if (!sessions.exists(owner, sessionId)) {
			throw new SessionNotFoundException();
		}
		AtomicLong last = new AtomicLong(afterSequence);
		liveUpdates.subscribe(owner, sessionId, () -> {
			List<StoredEvent> newEvents = events.findAfter(owner, sessionId, last.get());
			if (!newEvents.isEmpty()) {
				last.set(newEvents.getLast().sequence());
			}
			return newEvents;
		}, stream);
	}

}
