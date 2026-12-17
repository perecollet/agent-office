package dev.perecollet.agentoffice.domain.port;

import dev.perecollet.agentoffice.domain.model.HookEvent;

public interface EventStore {

	void save(HookEvent event);

}
