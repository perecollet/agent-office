package dev.perecollet.agentoffice.infrastructure.out.persistence;

import java.time.Instant;
import java.util.UUID;

import dev.perecollet.agentoffice.domain.model.HookEvent;
import dev.perecollet.agentoffice.domain.model.StoredEvent;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "events")
class EventEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	Long sequence;

	@ManyToOne(fetch = FetchType.LAZY)
	SessionEntity session;

	UUID eventId;

	String type;

	Instant occurredAt;

	@JdbcTypeCode(SqlTypes.JSON)
	EventPayload payload;

	static EventEntity from(HookEvent event, SessionEntity session) {
		EventEntity entity = new EventEntity();
		entity.session = session;
		entity.eventId = event.id();
		entity.type = event.type();
		entity.occurredAt = event.occurredAt();
		entity.payload = EventPayload.from(event);
		return entity;
	}

	StoredEvent toDomain() {
		return new StoredEvent(sequence, payload.toEvent(eventId, type, occurredAt, session.claudeSessionId,
				session.project.name));
	}

}
