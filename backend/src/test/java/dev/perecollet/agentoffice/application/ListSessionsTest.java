package dev.perecollet.agentoffice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import dev.perecollet.agentoffice.domain.model.OwnerId;
import dev.perecollet.agentoffice.domain.model.Project;
import dev.perecollet.agentoffice.domain.model.Session;
import dev.perecollet.agentoffice.domain.model.SessionState;
import dev.perecollet.agentoffice.domain.port.SessionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ListSessionsTest {

	private static final OwnerId OWNER = new OwnerId(UUID.randomUUID());

	@Mock
	private SessionRepository sessions;

	@InjectMocks
	private ListSessions listSessions;

	@Test
	void returns_the_sessions_of_the_owner() {
		Session session = new Session(new Project(OWNER, "project"), "session", SessionState.ACTIVE, Instant.EPOCH, null);
		when(sessions.findAll(OWNER)).thenReturn(List.of(session));

		assertThat(listSessions.execute(OWNER)).containsExactly(session);
	}

}
