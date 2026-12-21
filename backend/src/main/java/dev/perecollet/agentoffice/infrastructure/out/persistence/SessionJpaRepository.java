package dev.perecollet.agentoffice.infrastructure.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface SessionJpaRepository extends JpaRepository<SessionEntity, Long> {

	@Query("""
			select s from SessionEntity s join fetch s.project
			where s.ownerId = :ownerId
			and exists (select 1 from EventEntity e where e.session = s and e.type <> 'SessionEnd')
			order by s.startedAt desc, s.id desc
			""")
	List<SessionEntity> findAll(UUID ownerId);

	boolean existsByOwnerIdAndClaudeSessionId(UUID ownerId, String claudeSessionId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select s from SessionEntity s where s.ownerId = :ownerId and s.claudeSessionId = :sessionId")
	Optional<SessionEntity> findForUpdate(UUID ownerId, String sessionId);

	@Modifying
	@Query(nativeQuery = true, value = """
			insert into sessions (project_id, owner_id, claude_session_id, state, started_at, ended_at,
			 last_event_received_at)
			select id, owner_id, :sessionId, :state, :startedAt, :endedAt, :lastEventReceivedAt
			from projects where owner_id = :ownerId and name = :project
			on conflict (owner_id, claude_session_id) do nothing
			""")
	void insertIfAbsent(UUID ownerId, String project, String sessionId, String state, Instant startedAt,
			Instant endedAt, Instant lastEventReceivedAt);

}
