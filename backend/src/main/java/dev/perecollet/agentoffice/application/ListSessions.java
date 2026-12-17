package dev.perecollet.agentoffice.application;

import java.util.List;

import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.Session;
import dev.perecollet.agentoffice.domain.port.SessionRepository;
import org.springframework.stereotype.Service;

@Service
public class ListSessions {

	private final SessionRepository sessions;

	public ListSessions(SessionRepository sessions) {
		this.sessions = sessions;
	}

	public List<Session> execute(OwnerId owner) {
		return sessions.findAll(owner);
	}

}
