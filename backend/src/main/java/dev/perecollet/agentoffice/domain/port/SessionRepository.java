package dev.perecollet.agentoffice.domain.port;

import java.util.List;
import java.util.Optional;

import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.Session;

public interface SessionRepository {

	/** The most recently started first. Leaves out the sessions whose only events are {@code SessionEnd}. */
	List<Session> findAll(OwnerId owner);

	boolean exists(OwnerId owner, String sessionId);

	/** Locks the session until the transaction ends, so its events are recorded one by one. */
	Optional<Session> findForUpdate(OwnerId owner, String sessionId);

	/** Returns the stored session, also locked, which is another one if a parallel event created it first. */
	Session create(Session session);

	void update(Session session);

}
