package dev.perecollet.agentoffice.infrastructure.out.persistence;

import dev.perecollet.agentoffice.domain.model.HookEvent;
import dev.perecollet.agentoffice.domain.port.EventStore;
import org.springframework.stereotype.Component;

/** Stores nothing. Temporary, until events are persisted in Postgres (issue #14). */
@Component
class DiscardingEventStore implements EventStore {

	@Override
	public void save(HookEvent event) {
	}

}
