package dev.perecollet.agentoffice.domain.port;

import java.util.List;
import java.util.function.Supplier;

import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.StoredEvent;

public interface LiveUpdates {

	/**
	 * Tells the streams of the session that it has new events. Inside a transaction they are told after
	 * the commit, because they could not read the events before.
	 */
	void publish(OwnerId owner, String sessionId);

	/**
	 * Returns at once and feeds the stream until it fails.
	 * @param newEvents returns the events that it has not returned before. It is read once at the start
	 * and again after each {@link #publish}
	 */
	void subscribe(OwnerId owner, String sessionId, Supplier<List<StoredEvent>> newEvents, EventStream stream);

}
