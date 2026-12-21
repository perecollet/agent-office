package dev.perecollet.agentoffice.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import dev.perecollet.agentoffice.domain.model.IdleLimit;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.Session;
import dev.perecollet.agentoffice.domain.port.SessionRepository;
import org.springframework.stereotype.Service;

@Service
public class ListSessions {

	private final SessionRepository sessions;

	private final Clock clock;

	private final IdleLimit idleLimit;

	public ListSessions(SessionRepository sessions, Clock clock, IdleLimit idleLimit) {
		this.sessions = sessions;
		this.clock = clock;
		this.idleLimit = idleLimit;
	}

	public List<Session> execute(OwnerId owner) {
		Instant now = clock.instant();
		return sessions.findAll(owner).stream().filter(session -> session.isActive(now, idleLimit)).toList();
	}

}
