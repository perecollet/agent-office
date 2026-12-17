package dev.perecollet.agentoffice.domain.port;

import java.util.Optional;

import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.Session;

/** Both ways to get a session lock it until the transaction ends, so its events are recorded one by one. */
public interface SessionRepository {

	Optional<Session> findForUpdate(OwnerId owner, String sessionId);

	/** Returns the stored session, which is another one if a parallel event created it first. */
	Session create(Session session);

	void update(Session session);

}
