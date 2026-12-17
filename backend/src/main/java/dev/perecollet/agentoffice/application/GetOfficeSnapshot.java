package dev.perecollet.agentoffice.application;

import java.util.List;

import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.StoredEvent;
import dev.perecollet.agentoffice.domain.port.EventStore;
import dev.perecollet.agentoffice.domain.port.SessionRepository;
import org.springframework.stereotype.Service;

/** For now the office is the list of events of the session. Its computed state comes in milestone 3. */
@Service
public class GetOfficeSnapshot {

	private final SessionRepository sessions;

	private final EventStore events;

	public GetOfficeSnapshot(SessionRepository sessions, EventStore events) {
		this.sessions = sessions;
		this.events = events;
	}

	/** @throws SessionNotFoundException if the owner has no such session */
	public List<StoredEvent> execute(OwnerId owner, String sessionId) {
		if (!sessions.exists(owner, sessionId)) {
			throw new SessionNotFoundException();
		}
		return events.findBySession(owner, sessionId);
	}

}
