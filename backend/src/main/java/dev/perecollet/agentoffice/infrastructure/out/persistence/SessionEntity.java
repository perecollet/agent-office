package dev.perecollet.agentoffice.infrastructure.out.persistence;

import java.time.Instant;
import java.util.UUID;

import dev.perecollet.agentoffice.domain.model.Session;
import dev.perecollet.agentoffice.domain.model.SessionState;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Rows are inserted with SQL, see {@link SessionJpaRepository}. */
@Entity
@Table(name = "sessions")
class SessionEntity {

	@Id
	Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	ProjectEntity project;

	UUID ownerId;

	String claudeSessionId;

	@Enumerated(EnumType.STRING)
	SessionState state;

	Instant startedAt;

	Instant endedAt;

	Instant lastEventReceivedAt;

	void update(Session session) {
		state = session.state();
		startedAt = session.startedAt();
		endedAt = session.endedAt();
		lastEventReceivedAt = session.lastEventReceivedAt();
	}

	Session toDomain() {
		return new Session(project.toDomain(), claudeSessionId, state, startedAt, endedAt, lastEventReceivedAt);
	}

}
