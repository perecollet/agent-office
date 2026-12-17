package dev.perecollet.agentoffice.domain.port;

import dev.perecollet.agentoffice.domain.model.StoredEvent;

/** An open connection to one client. Sending throws an unchecked exception when the client is gone. */
public interface EventStream {

	void send(StoredEvent event);

	/** Sends something that the client ignores, so that nobody closes an idle connection. */
	void keepAlive();

	void close();

}
