package dev.perecollet.agentoffice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import dev.perecollet.agentoffice.domain.model.IdleLimit;
import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.Project;
import dev.perecollet.agentoffice.domain.model.Session;
import dev.perecollet.agentoffice.domain.model.SessionState;
import dev.perecollet.agentoffice.domain.port.SessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ListSessionsTest {

	private static final OwnerId OWNER = new OwnerId(UUID.randomUUID());
	private static final Project PROJECT = new Project(OWNER, "project");
	private static final Instant NOW = Instant.parse("2026-12-21T08:00:00Z");
	private static final IdleLimit LIMIT = new IdleLimit(Duration.ofHours(2));

	@Mock
	private SessionRepository sessions;

	private ListSessions listSessions;

	@BeforeEach
	void create_the_use_case_with_a_fixed_clock() {
		listSessions = new ListSessions(sessions, Clock.fixed(NOW, ZoneOffset.UTC), LIMIT);
	}

	@Test
	void returns_the_active_sessions_in_the_order_of_the_repository() {
		Session first = session("first", SessionState.ACTIVE, NOW);
		Session second = session("second", SessionState.ACTIVE, NOW.minus(LIMIT.value()));
		when(sessions.findAll(OWNER)).thenReturn(List.of(first, second));

		assertThat(listSessions.execute(OWNER)).containsExactly(first, second);
	}

	@Test
	void leaves_out_the_ended_and_the_idle_sessions() {
		Session active = session("active", SessionState.ACTIVE, NOW.minusSeconds(60));
		Session ended = session("ended", SessionState.ENDED, NOW);
		Session idle = session("idle", SessionState.ACTIVE, NOW.minus(LIMIT.value()).minusMillis(1));
		Session last = session("last", SessionState.ACTIVE, NOW);
		when(sessions.findAll(OWNER)).thenReturn(List.of(ended, active, idle, last));

		assertThat(listSessions.execute(OWNER)).containsExactly(active, last);
	}

	private static Session session(String id, SessionState state, Instant receivedAt) {
		Instant ended = state == SessionState.ENDED ? Instant.EPOCH.plusSeconds(1) : null;
		return new Session(PROJECT, id, state, Instant.EPOCH, ended, receivedAt);
	}

}
