package dev.perecollet.agentoffice.infrastructure.out.persistence;

import java.util.List;
import java.util.Optional;

import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.Project;
import dev.perecollet.agentoffice.domain.model.Session;
import dev.perecollet.agentoffice.domain.port.SessionRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional
class JpaSessionRepository implements SessionRepository {

	private final SessionJpaRepository sessions;

	JpaSessionRepository(SessionJpaRepository sessions) {
		this.sessions = sessions;
	}

	@Override
	@Transactional(readOnly = true)
	public List<Session> findAll(OwnerId owner) {
		return sessions.findAll(owner.value()).stream().map(SessionEntity::toDomain).toList();
	}

	@Override
	@Transactional(readOnly = true)
	public boolean exists(OwnerId owner, String sessionId) {
		return sessions.existsByOwnerIdAndClaudeSessionId(owner.value(), sessionId);
	}

	@Override
	public Optional<Session> findForUpdate(OwnerId owner, String sessionId) {
		return sessions.findForUpdate(owner.value(), sessionId).map(SessionEntity::toDomain);
	}

	@Override
	public Session create(Session session) {
		Project project = session.project();
		sessions.insertIfAbsent(project.owner().value(), project.name(), session.id(), session.state().name(),
				session.startedAt(), session.endedAt(), session.lastEventReceivedAt());
		return findForUpdate(project.owner(), session.id()).orElseThrow();
	}

	@Override
	public void update(Session session) {
		sessions.findForUpdate(session.project().owner().value(), session.id()).orElseThrow().update(session);
	}

}
