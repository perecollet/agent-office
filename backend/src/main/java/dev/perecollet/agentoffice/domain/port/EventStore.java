package dev.perecollet.agentoffice.domain.port;

import java.util.List;

import dev.perecollet.agentoffice.domain.model.HookEvent;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.StoredEvent;

public interface EventStore {

	/**
	 * Stores an event of an existing session.
	 * @return false if the event was already stored
	 */
	boolean save(OwnerId owner, HookEvent event);

	/** In the order in which the events occurred, not in arrival order. */
	List<StoredEvent> findBySession(OwnerId owner, String sessionId);

	/** The events with a higher sequence number, in sequence order. */
	List<StoredEvent> findAfter(OwnerId owner, String sessionId, long sequence);

}
