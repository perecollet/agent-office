package dev.perecollet.agentoffice.infrastructure.out.persistence;

import java.util.List;

import dev.perecollet.agentoffice.domain.model.HookEvent;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.StoredEvent;
import dev.perecollet.agentoffice.domain.port.EventStore;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional
class JpaEventStore implements EventStore {

	private final EventJpaRepository events;

	private final SessionJpaRepository sessions;

	JpaEventStore(EventJpaRepository events, SessionJpaRepository sessions) {
		this.events = events;
		this.sessions = sessions;
	}

	/**
	 * The lock on the session makes the check for a repeated event safe. It also makes the events of a
	 * session visible in sequence order, so a reader that resumes after a sequence number misses none.
	 */
	@Override
	public boolean save(OwnerId owner, HookEvent event) {
		SessionEntity session = sessions.findForUpdate(owner.value(), event.sessionId()).orElseThrow();
		if (events.existsBySessionAndEventId(session, event.id())) {
			return false;
		}
		events.save(EventEntity.from(event, session));
		return true;
	}

	@Override
	@Transactional(readOnly = true)
	public List<StoredEvent> findBySession(OwnerId owner, String sessionId) {
		return events.findBySession(owner.value(), sessionId).stream().map(EventEntity::toDomain).toList();
	}

	@Override
	@Transactional(readOnly = true)
	public List<StoredEvent> findAfter(OwnerId owner, String sessionId, long sequence) {
		return events.findAfter(owner.value(), sessionId, sequence).stream().map(EventEntity::toDomain).toList();
	}

}
