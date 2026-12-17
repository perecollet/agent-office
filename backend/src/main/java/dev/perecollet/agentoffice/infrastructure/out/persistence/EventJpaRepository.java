package dev.perecollet.agentoffice.infrastructure.out.persistence;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface EventJpaRepository extends JpaRepository<EventEntity, Long> {

	boolean existsBySessionAndEventId(SessionEntity session, UUID eventId);

	@Query("""
			select e from EventEntity e join fetch e.session s join fetch s.project
			where s.ownerId = :ownerId and s.claudeSessionId = :sessionId
			order by e.occurredAt, e.sequence
			""")
	List<EventEntity> findBySession(UUID ownerId, String sessionId);

	@Query("""
			select e from EventEntity e join fetch e.session s join fetch s.project
			where s.ownerId = :ownerId and s.claudeSessionId = :sessionId and e.sequence > :sequence
			order by e.sequence
			""")
	List<EventEntity> findAfter(UUID ownerId, String sessionId, long sequence);

}
